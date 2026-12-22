package com.truckerload.share

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.truckerload.BuildConfig
import com.truckerload.data.local.DatabaseStartup
import com.truckerload.data.preferences.AccountIds
import com.truckerload.data.preferences.AppThemeMode
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.BiometricUnlockStore
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.premium.PremiumAccess
import com.truckerload.data.share.PrefsShareImportIndex
import com.truckerload.data.share.PrefsSmartFileQuotaStore
import com.truckerload.di.UserComponentManager
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.domain.share.ShareImportCatalog
import com.truckerload.domain.share.ShareImportType
import com.truckerload.domain.share.SmartFileConfidence
import com.truckerload.domain.share.SmartFileQuota
import com.truckerload.domain.share.SmartFileVerdict
import com.truckerload.presentation.MainActivity
import com.truckerload.presentation.auth.BiometricUnlockGate
import com.truckerload.presentation.premium.PremiumPaywallOverlay
import com.truckerload.presentation.theme.TruckerLoadTheme
import com.truckerload.utils.AppLocale
import com.truckerload.utils.CrashReporting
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
    private var pickerRows by mutableStateOf<List<SharePickerRow>>(emptyList())
    private var pickerSelected by mutableStateOf<ShareImportType?>(null)
    private var pickerLabel by mutableStateOf("")
    private var pickerXlsHint by mutableStateOf(false)
    private var pickerLooksLike by mutableStateOf<ShareImportType?>(null)
    private var pickerVisible by mutableStateOf(false)
    private var previewVisible by mutableStateOf(false)
    private var paywallVisible by mutableStateOf(false)
    private var previewFiles: List<ShareKeptFile> = emptyList()
    private var previewVerdict by mutableStateOf<SmartFileVerdict?>(null)
    private var previewPages by mutableStateOf(1)
    private var remainingFree by mutableStateOf<Int?>(null)
    private var pickerFiles: List<ShareKeptFile> = emptyList()
    private var deliveryKey: String? = null
    private var importJob: Job? = null
    private var autoFillRunning = false
    private var resumeCheckRunning = false

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ShareReceiverRoot() }
        deliveryKey = ShareIntentReader.deliveryKey(intent)
        if (!resume(savedInstanceState)) consume(intent)
        resumePendingIfPremium()
    }

    @Composable
    private fun ShareReceiverRoot() {
        ShareReceiverTheme {
            val lockOn = remember { BiometricUnlockStore(applicationContext).isEnabled() }
            BiometricUnlockGate(enabled = lockOn) {
                ShareReceiverBody()
            }
        }
    }

    @Composable
    private fun ShareReceiverBody() {
        when {
            pickerVisible -> ShareTypePickerScreen(
                rows = pickerRows,
                selected = pickerSelected,
                fileLabel = pickerLabel,
                showXlsHint = pickerXlsHint,
                looksLike = pickerLooksLike,
                onSelect = { type ->
                    pickerSelected = type
                    deliveryKey?.let { key ->
                        ShareOnceStore(this@ShareReceiverActivity).savePicker(key, pickerFiles, type)
                    }
                },
                onImport = { confirmPicker() },
                onCancel = { cancelAndFinish() },
            )

            previewVisible && previewFiles.isNotEmpty() && previewVerdict != null -> {
                DocumentPreviewScreen(
                    file = previewFiles.first(),
                    verdict = previewVerdict!!,
                    pageCount = previewPages,
                    remainingFree = remainingFree,
                    onAutoFill = { onAutoFill() },
                    onChangeCategory = { openPickerFromPreview() },
                    onSaveToOther = { handoff(ShareImportType.OTHER) },
                    onCancel = { cancelAndFinish() },
                )
                if (paywallVisible) {
                    PremiumPaywallOverlay(
                        feature = PremiumFeature.SMART_FILE_IMPORT,
                        onDismiss = { onPaywallClosed() },
                    )
                }
            }

            else -> ShareReceiverScreen(
                checking = checking,
                message = message,
                onDone = { cancelAndFinish() },
                onViewLoad = null,
            )
        }
    }

    @Composable
    private fun ShareReceiverTheme(content: @Composable () -> Unit) {
        val settingsStore = remember { SettingsDataStore(applicationContext) }
        val appTheme by settingsStore.themeMode.collectAsStateWithLifecycle(
            initialValue = AppThemeMode.SYSTEM,
        )
        val oledDark by settingsStore.oledDark.collectAsStateWithLifecycle(initialValue = false)
        val darkTheme = when (appTheme) {
            AppThemeMode.DARK -> true
            AppThemeMode.LIGHT -> false
            AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        }
        TruckerLoadTheme(
            darkTheme = darkTheme,
            themeMode = appTheme,
            oledDark = oledDark,
            content = content,
        )
    }

    private fun resume(saved: Bundle?): Boolean {
        val pending = SharePendingStore(this).load()
        val coldPending = pending != null && saved == null && ShareIntentReader.read(intent) == null
        val restored = savedPreview(saved) ?: prefsPreview()
        return when {
            coldPending -> {
                showPreview(pending!!.files, pending.verdict, pageCount = 1)
                true
            }

            restored != null -> {
                showPreview(restored.first, restored.second, restored.third)
                true
            }

            else -> heldMessage(saved)
        }
    }

    private fun savedPreview(saved: Bundle?): Triple<List<ShareKeptFile>, SmartFileVerdict, Int>? {
        val previewing = saved != null && saved.getBoolean(KEY_PREVIEW, false)
        val files = if (previewing) ShareKeptFileCodec.decode(saved!!.getString(KEY_FILES)) else emptyList()
        val kind = saved?.getString(KEY_KIND)?.let {
            runCatching { com.truckerload.domain.share.InboundKind.valueOf(it) }.getOrNull()
        }
        val confidence = saved?.getString(KEY_CONF)?.let {
            runCatching { SmartFileConfidence.valueOf(it) }.getOrNull()
        } ?: SmartFileConfidence.LOW
        return if (kind != null && files.isNotEmpty()) {
            Triple(files, SmartFileVerdict(kind, confidence), saved?.getInt(KEY_PAGES, 1) ?: 1)
        } else {
            null
        }
    }

    private fun prefsPreview(): Triple<List<ShareKeptFile>, SmartFileVerdict, Int>? {
        val pending = SharePendingStore(this).load() ?: return null
        return Triple(pending.files, pending.verdict, 1)
    }

    private fun heldMessage(saved: Bundle?): Boolean {
        if (saved == null) return false
        checking = saved.getBoolean(KEY_CHECKING, false)
        message = saved.getString(KEY_MESSAGE)?.let { runCatching { ShareReceiverMessage.valueOf(it) }.getOrNull() }
        return message != null || !checking
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_CHECKING, checking)
        outState.putString(KEY_MESSAGE, message?.name)
        outState.putBoolean(KEY_PREVIEW, previewVisible)
        outState.putString(KEY_FILES, ShareKeptFileCodec.encode(previewFiles.ifEmpty { pickerFiles }))
        outState.putString(KEY_KIND, previewVerdict?.kind?.name)
        outState.putString(KEY_CONF, previewVerdict?.confidence?.name)
        outState.putInt(KEY_PAGES, previewPages)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val key = ShareIntentReader.deliveryKey(intent)
        if (key != null && key == deliveryKey) return
        deliveryKey = key
        consume(intent)
    }

    override fun onResume() {
        super.onResume()
        resumePendingIfPremium()
    }

    private fun consume(intent: Intent?) {
        importJob?.cancel()
        checking = true
        message = null
        pickerVisible = false
        previewVisible = false
        paywallVisible = false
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
                is ShareOutcome.Preview -> {
                    SharePendingStore(this@ShareReceiverActivity).save(
                        outcome.files,
                        outcome.verdict,
                        autoFillArmed = false,
                    )
                    showPreview(outcome.files, outcome.verdict, outcome.pageCount)
                }

                ShareOutcome.TooLarge -> show(ShareReceiverMessage.TOO_LARGE)

                ShareOutcome.Unreadable -> show(ShareReceiverMessage.UNREADABLE)

                ShareOutcome.Unsupported -> show(ShareReceiverMessage.UNSUPPORTED)
            }
        }
    }

    private fun showPreview(files: List<ShareKeptFile>, verdict: SmartFileVerdict, pageCount: Int) {
        val generation = ++previewGeneration
        if (files.isEmpty()) {
            show(ShareReceiverMessage.UNREADABLE)
            return
        }
        previewFiles = files
        previewVerdict = verdict
        previewPages = pageCount
        previewVisible = true
        pickerVisible = false
        checking = false
        message = null
        remainingFree = null
        // The billing cache opens off the main thread; read Premium only after it is loaded,
        // otherwise a paying driver briefly sees the free-import counter.
        lifecycleScope.launch {
            val remaining = quotaLabel()
            if (generation == previewGeneration && previewVisible) remainingFree = remaining
        }
        deliveryKey?.let { key -> ShareOnceStore(this).savePicker(key, files, verdict.shareType) }
    }

    /** Bumped on every new preview so a late quota read cannot overwrite a newer preview. */
    private var previewGeneration = 0

    /**
     * Premium after the cached Play answer is loaded. On the main thread
     * [PremiumAccess.status] still says "locked" until the cache opens, so wait off the main
     * thread, the same way CameraViewModel reads the proof-stamp entitlement.
     */
    private suspend fun premiumUnlocked(): Boolean = withContext(Dispatchers.IO) {
        PremiumAccess.get(applicationContext).isUnlocked()
    }

    private suspend fun quotaLabel(): Int? {
        val premium = premiumUnlocked()
        val month = SmartFileQuota.monthKey(System.currentTimeMillis())
        return if (premium) {
            null
        } else {
            SmartFileQuota.remaining(PrefsSmartFileQuotaStore(this).used(month), premium = false)
        }
    }

    private fun onAutoFill() {
        val verdict = previewVerdict ?: return
        // Ignore a second tap while the first one still waits for the billing cache.
        if (autoFillRunning) return
        autoFillRunning = true
        val generation = previewGeneration
        lifecycleScope.launch {
            try {
                val premium = premiumUnlocked()
                if (generation != previewGeneration || previewVerdict !== verdict) return@launch
                val store = PrefsSmartFileQuotaStore(this@ShareReceiverActivity)
                val month = SmartFileQuota.monthKey(System.currentTimeMillis())
                val used = withContext(Dispatchers.IO) { store.used(month) }
                when {
                    !SmartFileQuota.canAutoFill(used, premium) -> {
                        SharePendingStore(this@ShareReceiverActivity).save(previewFiles, verdict, autoFillArmed = true)
                        paywallVisible = true
                    }

                    else -> {
                        if (!premium) withContext(Dispatchers.IO) { store.increment(month) }
                        remainingFree = quotaLabel()
                        if (verdict.needsPicker) openPickerFromPreview() else handoff(verdict.shareType)
                    }
                }
            } finally {
                autoFillRunning = false
            }
        }
    }

    private fun onPaywallClosed() {
        paywallVisible = false
        lifecycleScope.launch {
            if (premiumUnlocked()) resumeArmedAutoFill()
        }
    }

    private fun resumePendingIfPremium() {
        val pending = SharePendingStore(this).load()
        if (pending == null || !pending.autoFillArmed) return
        // onCreate and onResume can both land here before the billing cache is loaded.
        if (resumeCheckRunning) return
        resumeCheckRunning = true
        lifecycleScope.launch {
            try {
                if (!premiumUnlocked()) return@launch
                // Re-read after the wait: the armed auto-fill may already have been resumed or cancelled.
                val latest = SharePendingStore(this@ShareReceiverActivity).load() ?: return@launch
                if (!latest.autoFillArmed) return@launch
                previewFiles = latest.files
                previewVerdict = latest.verdict
                resumeArmedAutoFill()
            } finally {
                resumeCheckRunning = false
            }
        }
    }

    private fun resumeArmedAutoFill() {
        val verdict = previewVerdict ?: return
        SharePendingStore(this).save(previewFiles, verdict, autoFillArmed = false)
        if (verdict.needsPicker) openPickerFromPreview() else handoff(verdict.shareType)
    }

    private fun openPickerFromPreview() {
        val files = previewFiles
        val guess = previewVerdict?.shareType
        pickerLooksLike = guess.takeIf { previewVerdict?.confidence != SmartFileConfidence.HIGH }
        showPicker(files, guess)
    }

    private fun showPicker(files: List<ShareKeptFile>, selected: ShareImportType?) {
        if (files.isEmpty()) {
            show(ShareReceiverMessage.UNREADABLE)
            return
        }
        pickerFiles = files
        pickerRows = SharePickerRows.rows(files)
        pickerSelected = SharePickerRows.selection(pickerRows, selected)
        pickerLabel = files.first().displayName
        pickerXlsHint = SharePickerRows.showXlsHint(files)
        pickerVisible = true
        previewVisible = false
        checking = false
        message = null
        deliveryKey?.let { key -> ShareOnceStore(this).savePicker(key, files, pickerSelected) }
    }

    private fun confirmPicker() {
        val selected = pickerSelected ?: return
        handoff(selected)
    }

    private fun handoff(type: ShareImportType) {
        val files = pickerFiles.ifEmpty { previewFiles }
        val plan = ShareHandoffPlan.plan(type, files) ?: return
        val store = ShareOnceStore(this)
        store.saveHandoff(plan.first, plan.second, type)
        store.clearPicker()
        SharePendingStore(this).clear()
        pickerVisible = false
        previewVisible = false
        openRoute(ShareImportCatalog.routeToken(plan.first))
    }

    private fun cancelAndFinish() {
        discardStagedFiles(previewFiles.ifEmpty { pickerFiles })
        SharePendingStore(this).clear()
        ShareOnceStore(this).clearPicker()
        ShareOnceStore(this).clearBanner()
        finish()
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
                index = PrefsShareImportIndex(applicationContext, component.userId),
                existingTripId = { trip -> component.loadRepository.getByTripId(trip)?.id },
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
        previewVisible = false
        pickerVisible = false
    }

    private fun openRoute(route: String) {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_ROUTE, route)
            },
        )
        finish()
    }

    private companion object {
        const val TAG = "ShareReceiver"
        private const val KEY_CHECKING = "share_checking"
        private const val KEY_MESSAGE = "share_message"
        private const val KEY_PREVIEW = "share_preview"
        private const val KEY_FILES = "share_files"
        private const val KEY_KIND = "share_kind"
        private const val KEY_CONF = "share_conf"
        private const val KEY_PAGES = "share_pages"
    }
}
