package com.truckerload.sync

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.truckerload.data.local.DatabaseStartup
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.remote.TelegramUpdate
import com.truckerload.di.userComponentManager
import com.truckerload.sync.telegram.PoisonDecision
import com.truckerload.sync.telegram.TelegramApiClient
import com.truckerload.sync.telegram.TelegramMessageParser
import com.truckerload.sync.telegram.TelegramPollStatus
import com.truckerload.sync.telegram.TelegramRetryPolicy
import com.truckerload.sync.telegram.TelegramStateMachine
import com.truckerload.sync.telegram.TelegramSyncRunResult
import com.truckerload.sync.telegram.TelegramSyncScheduler
import com.truckerload.sync.telegram.TelegramUpdateDispatcher
import com.truckerload.sync.telegram.poisonDecision
import com.truckerload.utils.LogRedactor
import com.truckerload.utils.logFailure
import com.truckerload.utils.runCatchingCancellable
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Shared Telegram long-poll + parse + DB + reply coordinator for Worker and ForegroundService.
 *
 * Facade over [TelegramApiClient], [TelegramMessageParser], [TelegramSyncScheduler],
 * [TelegramStateMachine], and [TelegramUpdateDispatcher].
 */
class TelegramBotSyncEngine(private val context: Context) {

    private val messageParser = TelegramMessageParser(context)
    private val syncScheduler = TelegramSyncScheduler(context)

    suspend fun runOnce(token: String, expectedUserId: String? = null): SyncRunResult {
        if (!DatabaseStartup.awaitReadyOrFalse()) {
            return SyncRunResult(skipped = true, processedUpdates = 0, nextDelaySeconds = 15)
        }
        if (token.isBlank()) {
            return SyncRunResult(skipped = true, processedUpdates = 0, nextDelaySeconds = 60)
        }
        val lockResult = TelegramPollCoordinator.withPollLock {
            runOnceLocked(token, expectedUserId)
        }
        return when (lockResult) {
            is TelegramPollCoordinator.PollLockResult.Contention ->
                SyncRunResult(
                    skipped = true,
                    processedUpdates = 0,
                    nextDelaySeconds = 5,
                    pollLockContention = true,
                )
            is TelegramPollCoordinator.PollLockResult.Acquired ->
                lockResult.value
        }
    }

    private suspend fun runOnceLocked(token: String, expectedUserId: String?): SyncRunResult {
        val userId = AuthStore(context).currentUserIdOrNull()
        if (userId.isNullOrBlank()) {
            Log.w(TAG, "No active user session — skip Telegram sync")
            return SyncRunResult(skipped = true, processedUpdates = 0, nextDelaySeconds = 60)
        }
        // FIX: refuse to write when poller account ≠ current session
        if (expectedUserId != null && expectedUserId != userId) {
            Log.w(TAG, "Session user mismatch expected=$expectedUserId active=$userId — skip")
            return SyncRunResult(skipped = true, processedUpdates = 0, nextDelaySeconds = 5)
        }
        val prefs = syncScheduler.prefsForUser(userId)
        val settingsDataStore = SettingsDataStore(context)
        var nextRequestOffset = syncScheduler.loadNextRequestOffset(prefs, settingsDataStore)
        Log.d(TAG, "📥 Last update offset (next request): $nextRequestOffset user=$userId")

        val apiClient = TelegramApiClient.create(context, token)
        val dispatcher = TelegramUpdateDispatcher(context, apiClient, messageParser)
        val stateMachine = TelegramStateMachine(prefs)

        // FIX: use session-scoped graph — same DB as ViewModels, survives account binding correctly
        val userComponent = context.userComponentManager().startSession(userId)
        val db = userComponent.database
        val loadRepository = userComponent.loadRepository
        val paycheckRepository = userComponent.paycheckRepository
        val dieselRepository = userComponent.dieselRepository
        val chatRestore = TelegramChatRestore(db.telegramInboxDao(), TelegramMessageArchive(context, userId))

        val result = apiClient.getUpdates(
            offset = nextRequestOffset.takeIf { it > 0L },
            timeoutSeconds = 25,
        ).getOrElse { e ->
            return apiClient.mapGetUpdatesFailure(e).toPublic()
        }

        TelegramPollStatus.record(prefs, System.currentTimeMillis())
        Log.d(TAG, "📥 Received ${result.updates.size} updates (rawMax=${result.rawMaxUpdateId})")

        val batch = Batch(apiClient, prefs, settingsDataStore)
        var processed = 0
        var stoppedOnFailure = false
        for (update in result.updates) {
            if (update.updateId + 1 <= nextRequestOffset) {
                Log.d(TAG, "⏭️ Skipping already processed updateId=${update.updateId}")
                continue
            }
            processed++
            Log.d(TAG, "📥 Processing updateId=${update.updateId}")
            val next = processUpdate(batch, update) {
                dispatcher.handleUpdate(
                    update = update,
                    loadRepository = loadRepository,
                    paycheckRepository = paycheckRepository,
                    dieselRepository = dieselRepository,
                    chatRestore = chatRestore,
                    prefs = prefs,
                    stateMachine = stateMachine,
                )
            }
            if (next == null) {
                stoppedOnFailure = true
                break
            }
            nextRequestOffset = next
        }

        if (!stoppedOnFailure) {
            for (skippedId in result.unparsedUpdateIds.sorted()) {
                if (skippedId + 1 <= nextRequestOffset) continue
                Log.d(TAG, "⏭️ Advancing past unhandled updateId=$skippedId")
                nextRequestOffset = skippedId + 1
                syncScheduler.persistNextRequestOffset(prefs, settingsDataStore, nextRequestOffset)
            }
        }

        val nextDelay = syncScheduler.nextDelaySeconds(processed, result.updates.isNotEmpty())
        Log.d(TAG, "📥 runOnce done processed=$processed nextOffset=$nextRequestOffset")
        return SyncRunResult(skipped = false, processedUpdates = processed, nextDelaySeconds = nextDelay)
    }

    internal class Batch(
        val apiClient: TelegramApiClient,
        val prefs: android.content.SharedPreferences,
        val settingsDataStore: SettingsDataStore,
    )

    /**
     * Handles one update. Returns the next request offset, or null to stop the batch and
     * retry this update on the next poll.
     *
     * The attempt is counted before handling, with a synchronous write. An update that kills
     * the process (OOM, a native crash, or before this fix any exception outside the reported
     * subset) never reached the failure branch, so one message could crash the app on every
     * background poll. After [MAX_POISON_RETRIES] attempts the update is skipped.
     */
    internal suspend fun processUpdate(batch: Batch, update: TelegramUpdate, handle: suspend () -> Unit): Long? {
        val attempt = recordAttempt(batch.prefs, update.updateId)
        val next = if (attempt > MAX_POISON_RETRIES) {
            deadLetter(batch, update)
        } else {
            tryUpdate(batch, update, attempt, handle)
        }
        return next
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun tryUpdate(batch: Batch, update: TelegramUpdate, tries: Int, block: suspend () -> Unit): Long? {
        val failure: Throwable? = try {
            block()
            null
        } catch (e: CancellationException) {
            // A cancelled poll is not a failure of this update.
            setAttempts(batch.prefs, update.updateId, tries - 1)
            throw e
        } catch (e: Exception) {
            // Any exception, not only the reported ones: the rest used to escape to the
            // poller's scope and crash the process.
            e
        } catch (e: StackOverflowError) {
            // Deep regex backtracking on a very long message.
            e
        }
        val next = when {
            failure == null -> {
                val offset = update.updateId + 1
                syncScheduler.persistNextRequestOffset(batch.prefs, batch.settingsDataStore, offset)
                clearPoisonFailures(batch.prefs, update.updateId)
                offset
            }

            else -> {
                Log.e(
                    TAG,
                    "handleUpdate failed for updateId=${update.updateId}: ${LogRedactor.redact(failure.message)}",
                    LogRedactor.redactThrowable(failure),
                )
                if (poisonDecision(tries, MAX_POISON_RETRIES) == PoisonDecision.RETRY) {
                    // Wait 5 s before the second try and 15 s before the third, instead of
                    // retrying back to back on the next poll.
                    delay(TelegramRetryPolicy.poisonBackoffMs(tries))
                    null
                } else {
                    deadLetter(batch, update)
                }
            }
        }
        return next
    }

    /** Skips one update that keeps failing, so it cannot stall or crash the poll forever. */
    private suspend fun deadLetter(batch: Batch, update: TelegramUpdate): Long {
        Log.e(TAG, "Dead-letter updateId=${update.updateId} after $MAX_POISON_RETRIES attempts")
        val next = update.updateId + 1
        syncScheduler.persistNextRequestOffset(batch.prefs, batch.settingsDataStore, next)
        clearPoisonFailures(batch.prefs, update.updateId)
        runCatchingCancellable {
            batch.apiClient.sendMessage(
                update.chatId,
                context.getString(com.truckerload.R.string.sync_update_skipped_error),
            )
        }.onFailure { notice ->
            logFailure(TAG, "dead-letter notice failed", notice)
        }
        return next
    }

    data class SyncRunResult(
        val skipped: Boolean,
        val processedUpdates: Int,
        val nextDelaySeconds: Long,
        val error: String? = null,
        val pollLockContention: Boolean = false,
        val retryAfterHonored: Boolean = false,
    )

    private fun TelegramSyncRunResult.toPublic() = SyncRunResult(
        skipped = skipped,
        processedUpdates = processedUpdates,
        nextDelaySeconds = nextDelaySeconds,
        error = error,
        retryAfterHonored = retryAfterHonored,
    )

    companion object {
        private const val TAG = "TelegramBotSync"
        private const val MAX_POISON_RETRIES = 3
        private const val KEY_POISON_PREFIX = "poison_fail_"

        fun telegramSyncPrefs(context: Context, userId: String) =
            TelegramSyncScheduler.telegramSyncPrefs(context, userId)

        suspend fun sendFileToTelegram(
            context: Context,
            token: String,
            chatId: Long,
            file: File,
        ): Result<Unit> = TelegramApiClient.sendFileToTelegram(context, token, chatId, file)

        /** Counts one handling attempt. Written with commit() so it survives a process crash. */
        private fun recordAttempt(prefs: android.content.SharedPreferences, updateId: Long): Int {
            val key = KEY_POISON_PREFIX + updateId
            val next = prefs.getInt(key, 0) + 1
            prefs.edit(commit = true) { putInt(key, next) }
            return next
        }

        private fun setAttempts(prefs: android.content.SharedPreferences, updateId: Long, count: Int) {
            val key = KEY_POISON_PREFIX + updateId
            if (count <= 0) {
                prefs.edit { remove(key) }
            } else {
                prefs.edit { putInt(key, count) }
            }
        }

        private fun clearPoisonFailures(prefs: android.content.SharedPreferences, updateId: Long) {
            prefs.edit { remove(KEY_POISON_PREFIX + updateId) }
        }
    }
}
