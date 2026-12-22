package com.truckerload.presentation.screens.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.premium.PremiumOfferStore
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.components.DashboardHero
import com.truckerload.presentation.components.verticalContentScroll
import com.truckerload.presentation.premium.rememberPremiumAccess
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.LocalTruckColors

/**
 * First-run Telegram bot wizard: honest Premium note → BotFather key → link the chat.
 * The screen stays open after the key is saved; loads only arrive once the chat is linked.
 */
@Composable
fun TelegramOnboardingScreen(onCompleted: () -> Unit, onSkip: () -> Unit) {
    TelegramOnboardingScreen(onCompleted, onSkip, hiltViewModel())
}

@Composable
internal fun TelegramOnboardingScreen(onCompleted: () -> Unit, onSkip: () -> Unit, vm: TelegramOnboardingViewModel) {
    val context = LocalContext.current
    val userId by vm.userId.collectAsStateWithLifecycle()
    val premium by rememberPremiumAccess().status.collectAsStateWithLifecycle()
    var tokenSaved by rememberSaveable { mutableStateOf(false) }
    val pairedChatId by vm.pairedChatId.collectAsStateWithLifecycle()
    val step = TelegramOnboardingFlow.step(premium.allows(PremiumFeature.TELEGRAM), tokenSaved)

    fun finish(skipped: Boolean) {
        vm.markCompleted()
        if (skipped) onSkip() else onCompleted()
    }

    TelegramOnboardingContent(
        step = step,
        pairedChatId = pairedChatId,
        accountReady = !userId.isNullOrBlank(),
        onPremiumLater = {
            // The bot step already showed the Premium offer; do not stack the first-run dialog on top.
            PremiumOfferStore(context).markHandled()
            finish(skipped = true)
        },
        onTokenSaved = {
            // The key is stored; a restart must not reopen the wizard.
            vm.markCompleted()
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
    pairedChatId: Long? = null,
    accountReady: Boolean = true,
) {
    val tc = LocalTruckColors.current
    Scaffold(
        containerColor = BentoGlassTheme.ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // The Premium step sells every paid tool, so it is titled Premium, not the bot (t740u).
            val heroTitle = if (step == TelegramOnboardingStep.PREMIUM) {
                R.string.premium_title
            } else {
                R.string.telegram_onboarding_title
            }
            DashboardHero(title = stringResource(heroTitle))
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
            if (step != TelegramOnboardingStep.PAIR && step != TelegramOnboardingStep.PREMIUM) {
                Text(
                    text = stringResource(R.string.telegram_onboarding_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = tc.TextSecondary,
                )
            }
            when (step) {
                TelegramOnboardingStep.PREMIUM -> TelegramOnboardingPremiumStep(onLater = onPremiumLater)

                TelegramOnboardingStep.TOKEN -> TelegramOnboardingTokenStep(onSaved = onTokenSaved, onLater = onLater)

                TelegramOnboardingStep.PAIR -> TelegramOnboardingPairStep(
                    pairedChatId = pairedChatId,
                    accountReady = accountReady,
                    onDone = onDone,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
