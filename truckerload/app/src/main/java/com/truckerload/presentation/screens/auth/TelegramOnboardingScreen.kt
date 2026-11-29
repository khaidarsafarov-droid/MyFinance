package com.truckerload.presentation.screens.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.preferences.TelegramOnboardingStore
import com.truckerload.data.premium.PremiumOfferStore
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.presentation.components.DashboardHero
import com.truckerload.presentation.components.verticalContentScroll
import com.truckerload.presentation.di.AccountSessionViewModel
import com.truckerload.presentation.premium.PremiumPurchaseButton
import com.truckerload.presentation.premium.rememberPremiumAccess
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors

/**
 * First-run Telegram bot wizard: honest Premium note → BotFather key → link the chat.
 * The screen stays open after the key is saved; loads only arrive once the chat is linked.
 */
@Composable
fun TelegramOnboardingScreen(onCompleted: () -> Unit, onSkip: () -> Unit, account: AccountSessionViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val userId = account.currentUserIdOrNull()
    val onboardingStore = remember(userId) { TelegramOnboardingStore(context, userId) }
    val premium by rememberPremiumAccess().status.collectAsStateWithLifecycle()
    var tokenSaved by rememberSaveable { mutableStateOf(false) }
    val step = TelegramOnboardingFlow.step(premium.allows(PremiumFeature.TELEGRAM), tokenSaved)

    fun finish(skipped: Boolean) {
        onboardingStore.markCompleted()
        if (skipped) onSkip() else onCompleted()
    }

    TelegramOnboardingContent(
        step = step,
        onPremiumLater = {
            // The bot step already showed the Premium offer; do not stack the first-run dialog on top.
            PremiumOfferStore(context).markHandled()
            finish(skipped = true)
        },
        onTokenSaved = {
            // The key is stored; a restart must not reopen the wizard.
            onboardingStore.markCompleted()
            tokenSaved = true
        },
        onLater = { finish(skipped = true) },
        onDone = { finish(skipped = false) },
    )
}

/** Stateless wizard body. Split out so screenshot tests can render each step without Hilt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TelegramOnboardingContent(
    step: TelegramOnboardingStep,
    onPremiumLater: () -> Unit,
    onTokenSaved: () -> Unit,
    onLater: () -> Unit,
    onDone: () -> Unit,
) {
    val tc = LocalTruckColors.current
    Scaffold(
        containerColor = BentoGlassTheme.ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DashboardHero(title = stringResource(R.string.telegram_onboarding_title))
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalContentScroll()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (step != TelegramOnboardingStep.PAIR) {
                Text(
                    text = stringResource(R.string.telegram_onboarding_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = tc.TextSecondary,
                )
            }
            when (step) {
                TelegramOnboardingStep.PREMIUM -> TelegramOnboardingPremiumStep(onLater = onPremiumLater)
                TelegramOnboardingStep.TOKEN -> TelegramOnboardingTokenStep(onSaved = onTokenSaved, onLater = onLater)
                TelegramOnboardingStep.PAIR -> TelegramOnboardingPairStep(onDone = onDone)
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun TelegramOnboardingPremiumStep(onLater: () -> Unit) {
    val tc = LocalTruckColors.current
    val brand = LocalBrandPalette.current
    val access = rememberPremiumAccess()
    var quote by remember { mutableStateOf<PremiumOfferQuote?>(null) }
    LaunchedEffect(access) { quote = access.loadOffer() }

    Text(
        text = stringResource(R.string.telegram_onboarding_premium_title),
        style = MaterialTheme.typography.titleMedium,
        color = brand.goldTagText,
    )
    Text(
        text = stringResource(R.string.telegram_onboarding_premium_body),
        style = MaterialTheme.typography.bodyMedium,
        color = tc.TextPrimary,
    )
    val current = quote
    TelegramOnboardingFlow.premiumNoteRes(current)?.let { res ->
        Text(
            text = stringResource(res, current?.formattedPrice.orEmpty()),
            style = MaterialTheme.typography.bodyMedium,
            color = tc.TextSecondary,
        )
    }
    PremiumPurchaseButton(modifier = Modifier.fillMaxWidth().height(52.dp))
    TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.telegram_onboarding_later), color = tc.TextSecondary)
    }
    Text(
        text = stringResource(R.string.telegram_onboarding_skip_hint),
        style = MaterialTheme.typography.bodySmall,
        color = tc.TextSecondary,
    )
}
