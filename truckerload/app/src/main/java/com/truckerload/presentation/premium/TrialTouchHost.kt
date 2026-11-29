package com.truckerload.presentation.premium

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.data.local.AppDatabase
import com.truckerload.data.premium.PremiumTrialStore
import com.truckerload.domain.premium.PremiumTrialPolicy
import com.truckerload.domain.premium.ShownTouch
import com.truckerload.domain.premium.TrialEvent
import com.truckerload.domain.premium.TrialNumbers
import com.truckerload.presentation.navigation.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The three in-app trial touches (day 7 recap, day 12 value report, trial ended). Each is
 * shown once, only at the end of an action (app open, load saved, analytics opened), and
 * never as a push notification. See [PremiumTrialPolicy.touchDue].
 */
@Composable
fun TrialTouchHost(currentRoute: String?) {
    val context = LocalContext.current
    val access = rememberPremiumAccess()
    val status by access.status.collectAsStateWithLifecycle()
    val store = remember { PremiumTrialStore(context) }
    val loads by rememberJournalLoadCount(initial = -1)
    var shown by remember { mutableStateOf<ShownTouch?>(null) }
    var lastLoads by remember { mutableStateOf(-1) }
    val scope = rememberCoroutineScope()
    val gate = remember { Mutex() }

    fun consider(event: TrialEvent) {
        scope.launch {
            gate.withLock {
                if (shown != null) return@withLock
                val due = withContext(Dispatchers.IO) {
                    PremiumTrialPolicy.touchDue(event, access.trialState(), store.shownTouches())
                } ?: return@withLock
                val numbers = withContext(Dispatchers.IO) { journalNumbers(context) }
                store.markShown(due)
                shown = ShownTouch(due, numbers, access.status.value.trialDaysLeft)
            }
        }
    }

    // App open, and again when the trial runs out while the app is open.
    LaunchedEffect(status.trialDaysLeft) { consider(TrialEvent.APP_OPEN) }
    LaunchedEffect(loads) {
        val previous = lastLoads
        lastLoads = loads
        if (previous >= 0 && loads > previous) {
            delay(AFTER_SAVE_DELAY_MS)
            consider(TrialEvent.LOAD_SAVED)
        }
    }
    LaunchedEffect(currentRoute) {
        if (currentRoute == Routes.ANALYTICS) consider(TrialEvent.ANALYTICS_OPENED)
    }

    shown?.let { TrialTouchSheet(shown = it, onDismiss = { shown = null }) }
}

/** Live number of saved loads in the active journal; waits while nobody is signed in. */
@Composable
fun rememberJournalLoadCount(initial: Int = 0): State<Int> {
    val context = LocalContext.current
    return produceState(initial) {
        awaitJournal(context).loadDao().watchActiveLoadCount().collect { value = it }
    }
}

/** Totals for the touches: loads, gross, miles and diesel of the whole journal. */
internal suspend fun journalNumbers(context: Context): TrialNumbers = runCatching {
    val db = AppDatabase.getInstanceForActiveUser(context) ?: return@runCatching TrialNumbers()
    val totals = db.loadDao().journalTotals()
    TrialNumbers(totals.loads, totals.grossCents, totals.miles, db.dieselDao().totalCents())
}.getOrDefault(TrialNumbers())

private suspend fun awaitJournal(context: Context): AppDatabase {
    while (true) {
        val db = withContext(Dispatchers.IO) {
            runCatching { AppDatabase.getInstanceForActiveUser(context) }.getOrNull()
        }
        if (db != null) return db
        delay(JOURNAL_RETRY_MS)
    }
}

/** The touch waits this long after a save, so the save itself finishes first. */
private const val AFTER_SAVE_DELAY_MS = 1_200L
private const val JOURNAL_RETRY_MS = 15_000L
