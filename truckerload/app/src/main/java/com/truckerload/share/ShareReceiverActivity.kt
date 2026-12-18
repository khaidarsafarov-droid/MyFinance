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
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.share.PrefsShareImportIndex
import com.truckerload.di.UserComponentManager
import com.truckerload.domain.share.ShareImportCatalog
import com.truckerload.domain.share.ShareImportType
import com.truckerload.presentation.MainActivity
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
    private var viewLoadId by mutableStateOf<String?>(null)
    private var pickerRows by mutableStateOf<List<SharePickerRow>>(emptyList())
    private var pickerSelected by mutableStateOf<ShareImportType?>(null)
    private var pickerLabel by mutableStateOf("")
    private var pickerXlsHint by mutableStateOf(false)
    private var pickerVisible by mutableStateOf(false)
    private var pickerFiles: List<ShareKeptFile> = emptyList()
    private var deliveryKey: String? = null
    private var importJob: Job? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ShareReceiverTheme {
                if (pickerVisible) {
                    ShareTypePickerScreen(
                        rows = pickerRows,
                        selected = pickerSelected,
                        fileLabel = pickerLabel,
                        showXlsHint = pickerXlsHint,
                        onSelect = { type ->
                            pickerSelected = type
                            deliveryKey?.let { key ->
                                ShareOnceStore(this@ShareReceiverActivity).savePicker(key, pickerFiles, type)
                            }
                        },
                        onImport = { confirmPicker() },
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
        deliveryKey = ShareIntentReader.deliveryKey(intent)
        if (!resume(savedInstanceState)) consume(intent)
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
        val done = finishedDelivery()
        val files = if (done) null else savedFiles(saved) ?: prefsFiles()
        if (files != null) showPicker(files.first, files.second)
        val held = files == null && !done && heldMessage(saved)
        return done || files != null || held
    }

    private fun finishedDelivery(): Boolean {
        val done = deliveryKey?.let { ShareOnceStore(this).isDone(it) } == true
        if (done) finish()
        return done
    }

    private fun savedFiles(saved: Bundle?): Pair<List<ShareKeptFile>, ShareImportType?>? {
        if (saved == null || !saved.getBoolean(KEY_PICKER, false)) return null
        checking = saved.getBoolean(KEY_CHECKING, false)
        message = saved.getString(KEY_MESSAGE)?.let { runCatching { ShareReceiverMessage.valueOf(it) }.getOrNull() }
        viewLoadId = saved.getString(KEY_LOAD)
        val files = ShareKeptFileCodec.decode(saved.getString(KEY_FILES))
        val selected = saved.getString(KEY_SELECTED)?.let { runCatching { ShareImportType.valueOf(it) }.getOrNull() }
        return files.takeIf { it.isNotEmpty() }?.let { it to selected }
    }

    private fun prefsFiles(): Pair<List<ShareKeptFile>, ShareImportType?>? {
        val key = deliveryKey ?: return null
        return ShareOnceStore(this).picker(key)
    }

    private fun heldMessage(saved: Bundle?): Boolean {
        if (saved == null) return false
        checking = saved.getBoolean(KEY_CHECKING, false)
        message = saved.getString(KEY_MESSAGE)?.let { runCatching { ShareReceiverMessage.valueOf(it) }.getOrNull() }
        viewLoadId = saved.getString(KEY_LOAD)
        return message != null || !checking
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_CHECKING, checking)
        outState.putString(KEY_MESSAGE, message?.name)
        outState.putString(KEY_LOAD, viewLoadId)
        outState.putBoolean(KEY_PICKER, pickerVisible)
        outState.putString(KEY_FILES, ShareKeptFileCodec.encode(pickerFiles))
        outState.putString(KEY_SELECTED, pickerSelected?.name)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val key = ShareIntentReader.deliveryKey(intent)
        if (key != null && (key == deliveryKey || ShareOnceStore(this).isDone(key))) return
        deliveryKey = key
        consume(intent)
    }

    private fun consume(intent: Intent?) {
        importJob?.cancel()
        checking = true
        message = null
        viewLoadId = null
        pickerVisible = false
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
                    rememberDone()
                    ShareImportBus.publish(
                        ShareImportNotice(loads = outcome.loads, kind = ShareNoticeKind.ADDED),
                    )
                    openLoads()
                }

                is ShareOutcome.Duplicate -> {
                    rememberDone()
                    viewLoadId = outcome.loadId
                    show(ShareReceiverMessage.DUPLICATE)
                }

                is ShareOutcome.ChooseType -> showPicker(outcome.files, outcome.preselect)

                ShareOutcome.TooLarge -> show(ShareReceiverMessage.TOO_LARGE)

                ShareOutcome.Unreadable -> show(ShareReceiverMessage.UNREADABLE)

                ShareOutcome.Unsupported -> show(ShareReceiverMessage.UNSUPPORTED)
            }
        }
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
        checking = false
        message = null
        deliveryKey?.let { key -> ShareOnceStore(this).savePicker(key, files, pickerSelected) }
    }

    private fun confirmPicker() {
        val selected = pickerSelected ?: return
        val plan = ShareHandoffPlan.plan(selected, pickerFiles) ?: return
        val (destination, files) = plan
        val store = ShareOnceStore(this)
        store.saveHandoff(destination, files)
        store.clearPicker()
        pickerVisible = false
        pickerFiles = emptyList()
        openRoute(ShareImportCatalog.routeToken(destination))
    }

    private fun rememberDone() {
        deliveryKey?.let { ShareOnceStore(this).markDone(it) }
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
        if (next != ShareReceiverMessage.DUPLICATE) viewLoadId = null
    }

    private fun openLoads() {
        openRoute("home")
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
        private const val KEY_PICKER = "share_picker"
        private const val KEY_FILES = "share_files"
        private const val KEY_SELECTED = "share_selected"
    }
}
