package com.truckerload.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.truckerload.BuildConfig
import com.truckerload.data.local.DatabaseStartup
import com.truckerload.data.preferences.AccountIds
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.share.PrefsShareImportIndex
import com.truckerload.di.UserComponentManager
import com.truckerload.domain.share.ImportDestination
import com.truckerload.domain.share.SharedImportCatalog
import com.truckerload.domain.share.SharedImportKind
import com.truckerload.presentation.MainActivity
import com.truckerload.presentation.theme.TruckerLoadTheme
import com.truckerload.utils.AppLocale
import com.truckerload.utils.CrashReporting
import java.io.File
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class ShareReceiverActivity : AppCompatActivity() {

    @Inject lateinit var authStore: AuthStore

    @Inject lateinit var userComponentManager: UserComponentManager

    private var checking by mutableStateOf(true)
    private var message by mutableStateOf<ShareReceiverMessage?>(null)
    private var viewLoadId by mutableStateOf<String?>(null)
    private var chooser by mutableStateOf<ShareChooserState?>(null)
    private var selectedKind by mutableStateOf<SharedImportKind?>(null)
    private var formatRejected by mutableStateOf(false)
    private var importJob: Job? = null
    private var handledKey: String? = null
    private var arrivalDone: Boolean = false

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TruckerLoadTheme(darkTheme = true) {
                val current = chooser
                if (current != null) {
                    ShareImportPicker(
                        fileName = current.displayName,
                        selected = selectedKind,
                        formatRejected = formatRejected,
                        onSelect = { kind ->
                            selectedKind = kind
                            formatRejected = false
                        },
                        onContinue = { confirmKind(current) },
                        onCancel = { finish() },
                    )
                } else {
                    ShareReceiverScreen(
                        checking = checking,
                        message = message,
                        onDone = { finish() },
                        onViewLoad = viewLoadId?.let { id -> { openExisting(id) } },
                    )
                }
            }
        }
        if (savedInstanceState != null && savedInstanceState.getBoolean(KEY_DONE)) {
            restore(savedInstanceState)
            if (chooser == null && message == null) openApp()
            return
        }
        consume(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_CHECKING, checking)
        outState.putString(KEY_MESSAGE, message?.name)
        outState.putString(KEY_LOAD, viewLoadId)
        outState.putBoolean(KEY_DONE, arrivalDone)
        outState.putString(KEY_HANDLED, handledKey)
        outState.putBoolean(KEY_FORMAT, formatRejected)
        outState.putString(KEY_SELECTED, selectedKind?.name)
        chooser?.let { state ->
            outState.putString(KEY_CHOOSER_PATH, state.path)
            outState.putString(KEY_CHOOSER_MIME, state.mime)
            outState.putString(KEY_CHOOSER_NAME, state.displayName)
            outState.putString(KEY_CHOOSER_TEXT, state.text)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val key = FuelShareIntents.intentKey(intent)
        if (arrivalDone && key == handledKey) return
        consume(intent)
    }

    private fun consume(intent: Intent?) {
        val key = FuelShareIntents.intentKey(intent)
        if (arrivalDone && key == handledKey) return
        handledKey = key
        arrivalDone = false
        importJob?.cancel()
        checking = true
        message = null
        viewLoadId = null
        chooser = null
        formatRejected = false
        when (val decision = FuelShareIntents.read(intent, ::displayName)) {
            is FuelShareDecision.ImportDiesel -> handDiesel(decision, intent?.type, key)
            is FuelShareDecision.RejectedFile -> show(ShareReceiverMessage.NOT_SPREADSHEET)
            FuelShareDecision.MissingFile -> show(ShareReceiverMessage.UNREADABLE)
            FuelShareDecision.NotFuel -> consumeLoad(intent)
        }
    }

    private fun consumeLoad(intent: Intent?) {
        val inbound = ShareIntentReader.read(intent)
        if (inbound == null) {
            show(ShareReceiverMessage.UNREADABLE)
            return
        }
        importJob = lifecycleScope.launch {
            val outcome = try {
                import(inbound)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "share import failed", error)
                CrashReporting.recordException(error)
                ShareOutcome.Unreadable
            } ?: return@launch
            when (outcome) {
                is ShareOutcome.Added -> {
                    ShareImportBus.publish(
                        ShareImportNotice(loads = outcome.loads, kind = ShareNoticeKind.ADDED),
                    )
                    arrivalDone = true
                    openLoads()
                }

                is ShareOutcome.Duplicate -> {
                    viewLoadId = outcome.loadId
                    show(ShareReceiverMessage.DUPLICATE)
                }

                is ShareOutcome.Rejected -> showChooser(outcome)

                ShareOutcome.TooLarge -> show(ShareReceiverMessage.TOO_LARGE)

                ShareOutcome.Unreadable -> show(ShareReceiverMessage.UNREADABLE)
            }
        }
    }

    private suspend fun import(inbound: ShareInbound): ShareOutcome? {
        if (!DatabaseStartup.awaitReadyOrFalse()) {
            show(ShareReceiverMessage.UNREADABLE)
            return null
        }
        authStore.awaitReady()
        val userId = resolveUserId()
        if (userId == null) {
            show(ShareReceiverMessage.SIGN_IN)
            return null
        }
        return withContext(Dispatchers.IO) {
            userComponentManager.startSession(userId)
            val component = userComponentManager.require()
            ShareImportPipeline(
                context = applicationContext,
                loadRepository = component.loadRepository,
                scanRepository = component.scanRepository,
                index = PrefsShareImportIndex(applicationContext, component.userId),
            ).run(inbound)
        }
    }

    private fun resolveUserId(): String? {
        authStore.currentUserIdOrNull()?.let { return it }
        if (BuildConfig.LOCAL_ONLY_MODE) {
            authStore.login(AccountIds.LOCAL_DEV, "local@truckerload.local", rememberMe = true)
            return AccountIds.LOCAL_DEV
        }
        return null
    }

    private fun show(next: ShareReceiverMessage) {
        checking = false
        message = next
        chooser = null
        arrivalDone = true
        if (next != ShareReceiverMessage.DUPLICATE) viewLoadId = null
    }

    private fun handDiesel(decision: FuelShareDecision.ImportDiesel, mime: String?, sourceKey: String) {
        importJob = lifecycleScope.launch {
            val file = withContext(Dispatchers.IO) {
                SharedImportFiles.copyUri(applicationContext, decision.uri, decision.displayName)
            }
            if (file == null) {
                show(ShareReceiverMessage.UNREADABLE)
            } else {
                stageAndOpen(file, mime, decision.displayName, ImportDestination.DIESEL_SPREADSHEET, sourceKey)
            }
        }
    }

    private fun showChooser(outcome: ShareOutcome.Rejected) {
        importJob = lifecycleScope.launch {
            val staged = withContext(Dispatchers.IO) { stashRejection(outcome) }
            if (staged == null) {
                show(ShareReceiverMessage.UNREADABLE)
            } else {
                presentChooser(staged, outcome.text)
            }
        }
    }

    private fun presentChooser(staged: ShareChooserState, text: String) {
        val guess = SharedImportDetector.guess(text, staged.displayName, staged.mime)
        chooser = staged
        selectedKind = SharedImportDetector.preselect(guess)
        formatRejected = false
        checking = false
        message = null
        arrivalDone = true
    }

    private fun stashRejection(outcome: ShareOutcome.Rejected): ShareChooserState? {
        val name = outcome.label.ifBlank { "shared.txt" }
        val file = outcome.file?.let { SharedImportFiles.copyFile(applicationContext, it, name) }
            ?: SharedImportFiles.writeText(applicationContext, outcome.text, name)
        if (file == null) return null
        return ShareChooserState(
            path = file.absolutePath,
            mime = outcome.mime,
            displayName = name,
            text = outcome.text,
            preselect = null,
        )
    }

    private fun confirmKind(current: ShareChooserState) {
        val kind = selectedKind
        val destination = kind?.let { SharedImportCatalog.destination(it, current.mime, current.displayName) }
        val file = File(current.path)
        when {
            kind == null -> Unit
            destination == null -> formatRejected = true
            !file.isFile -> show(ShareReceiverMessage.UNREADABLE)
            else -> stageAndOpen(file, current.mime, current.displayName, destination, "$handledKey:${kind.name}")
        }
    }

    private fun stageAndOpen(
        file: File,
        mime: String?,
        displayName: String,
        destination: ImportDestination,
        sourceKey: String,
    ) {
        PendingSharedImportStore.stage(
            applicationContext,
            PendingSharedImportStore.newItem(
                file = file,
                mime = mime,
                displayName = displayName,
                destination = destination,
                sourceKey = sourceKey,
            ),
        )
        arrivalDone = true
        openApp()
    }

    private fun openApp() {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
        )
        finish()
    }

    private fun displayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index < 0) null else cursor.getString(index)
        }
    }.getOrNull()

    private fun restore(saved: Bundle) {
        arrivalDone = true
        handledKey = saved.getString(KEY_HANDLED)
        checking = saved.getBoolean(KEY_CHECKING, false)
        message = saved.getString(KEY_MESSAGE)?.let { runCatching { ShareReceiverMessage.valueOf(it) }.getOrNull() }
        viewLoadId = saved.getString(KEY_LOAD)
        formatRejected = saved.getBoolean(KEY_FORMAT, false)
        selectedKind = saved.getString(KEY_SELECTED)?.let { runCatching { SharedImportKind.valueOf(it) }.getOrNull() }
        val path = saved.getString(KEY_CHOOSER_PATH)
        if (path != null) {
            chooser = ShareChooserState(
                path = path,
                mime = saved.getString(KEY_CHOOSER_MIME),
                displayName = saved.getString(KEY_CHOOSER_NAME).orEmpty(),
                text = saved.getString(KEY_CHOOSER_TEXT).orEmpty(),
                preselect = selectedKind,
            )
        }
    }

    private fun openLoads() {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_ROUTE, "home")
            },
        )
        finish()
    }

    private fun openExisting(loadId: String) {
        ShareImportBus.publish(
            ShareImportNotice(
                loads = listOf(ShareAddedLoad(loadId, tripId = "", missing = emptyList())),
                kind = ShareNoticeKind.ALREADY,
            ),
        )
        openLoads()
    }

    private companion object {
        const val TAG = "ShareReceiver"
        private const val KEY_CHECKING = "share_checking"
        private const val KEY_MESSAGE = "share_message"
        private const val KEY_LOAD = "share_load"
        private const val KEY_DONE = "share_done"
        private const val KEY_HANDLED = "share_handled"
        private const val KEY_FORMAT = "share_format"
        private const val KEY_SELECTED = "share_selected"
        private const val KEY_CHOOSER_PATH = "share_chooser_path"
        private const val KEY_CHOOSER_MIME = "share_chooser_mime"
        private const val KEY_CHOOSER_NAME = "share_chooser_name"
        private const val KEY_CHOOSER_TEXT = "share_chooser_text"
    }
}
