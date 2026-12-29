package com.prankcallai.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.prankcallai.app.data.model.AppMode
import com.prankcallai.app.ui.components.PrankCallBottomBar
import com.prankcallai.app.ui.screens.CallConfigScreen
import com.prankcallai.app.ui.screens.CallHistoryScreen
import com.prankcallai.app.ui.screens.CharacterSelectionScreen
import com.prankcallai.app.ui.screens.EnterNumberScreen
import com.prankcallai.app.ui.screens.HomeDashboardScreen
import com.prankcallai.app.ui.screens.LiveCallScreen
import com.prankcallai.app.ui.screens.SettingsScreen
import com.prankcallai.app.ui.viewmodel.CallViewModel
import com.prankcallai.app.ui.viewmodel.MainViewModel

@Composable
fun PrankCallNavHost(
    mainViewModel: MainViewModel,
    callViewModel: CallViewModel
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val preferences by mainViewModel.preferences.collectAsState()
    val callHistory by mainViewModel.callHistory.collectAsState()
    val totalCalls by mainViewModel.totalCallCount.collectAsState()
    val config by mainViewModel.config.collectAsState()
    val providerStatus by mainViewModel.providerStatus.collectAsState()
    val isCheckingProvider by mainViewModel.isCheckingProvider.collectAsState()
    val optOuts by mainViewModel.optOuts.collectAsState()

    val callState by callViewModel.state.collectAsState()
    val isSpeaking by callViewModel.isSpeaking.collectAsState()
    val isListening by callViewModel.isListening.collectAsState()
    val partialSpeechText by callViewModel.partialSpeechText.collectAsState()
    val speechError by callViewModel.speechError.collectAsState()
    val ttsStatus by callViewModel.ttsStatus.collectAsState()
    val availableVoices by callViewModel.availableVoices.collectAsState()

    val activeBanner = callState.bannerMessage ?: speechError ?: ttsStatus

    val bottomBarRoutes = setOf(
        AppRoute.Dashboard.route,
        AppRoute.Characters.route,
        AppRoute.History.route,
        AppRoute.Settings.route
    )

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        bottomBar = {
            if (currentRoute in bottomBarRoutes) {
                PrankCallBottomBar(currentRoute = currentRoute, onNavigate = navigateTab)
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppRoute.Dashboard.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            // A. Dashboard
            composable(AppRoute.Dashboard.route) {
                HomeDashboardScreen(
                    characters = mainViewModel.characters,
                    recentCalls = callHistory,
                    totalCalls = totalCalls,
                    activeMode = config.mode,
                    providerStatus = providerStatus,
                    onRefreshProvider = { mainViewModel.refreshProviderStatus() },
                    onStartNewCall = { navController.navigate(AppRoute.EnterNumber.route) },
                    onSelectCharacter = { c ->
                        mainViewModel.selectCharacter(c.id)
                        navController.navigate(AppRoute.EnterNumber.route)
                    },
                    onViewAllCharacters = { navigateTab(AppRoute.Characters.route) },
                    onViewHistory = { navigateTab(AppRoute.History.route) },
                    onOpenSettings = { navigateTab(AppRoute.Settings.route) }
                )
            }

            // B. Enter Number
            composable(AppRoute.EnterNumber.route) {
                EnterNumberScreen(
                    config = config,
                    providerStatus = providerStatus,
                    onBack = { navController.popBackStack() },
                    onCountryCodeChange = mainViewModel::updateCountryCode,
                    onPhoneChange = mainViewModel::updateLocalPhoneNumber,
                    onRecipientNameChange = mainViewModel::updateRecipientName,
                    onModeChange = mainViewModel::updateMode,
                    onContinueToConfig = { navController.navigate(AppRoute.Config.route) }
                )
            }

            // C. Character Selection
            composable(AppRoute.Characters.route) {
                CharacterSelectionScreen(
                    characters = mainViewModel.characters,
                    selectedCharacterId = config.characterId,
                    previewLanguage = config.language,
                    onPreviewVoice = { c -> callViewModel.previewVoice(c, config.language) },
                    onSelectAndConfigure = { c ->
                        mainViewModel.selectCharacter(c.id)
                        navController.navigate(AppRoute.EnterNumber.route)
                    }
                )
            }

            // D. Call Configuration
            composable(AppRoute.Config.route) {
                CallConfigScreen(
                    config = config,
                    characters = mainViewModel.characters,
                    providerStatus = providerStatus,
                    onBack = { navController.popBackStack() },
                    onModeChange = mainViewModel::updateMode,
                    onSelectCharacter = mainViewModel::selectCharacter,
                    onSelectLanguage = mainViewModel::updateLanguage,
                    onSelectScenario = mainViewModel::updateScenario,
                    onSelectCallerId = mainViewModel::updateSelectedCallerId,
                    onDurationChange = mainViewModel::updateDurationLimitSec,
                    onDisclosureChange = mainViewModel::updateAiDisclosureConfirmed,
                    onConsentChange = mainViewModel::updateRecipientConsentConfirmed,
                    onTranscribeChange = mainViewModel::updateConsentToTranscribe,
                    onStartCall = {
                        callViewModel.startCall(config)
                        navController.navigate(AppRoute.LiveCall.route)
                    }
                )
            }

            // E. Live Call Screen
            composable(AppRoute.LiveCall.route) {
                LiveCallScreen(
                    state = callState,
                    isSpeaking = isSpeaking,
                    isListening = isListening,
                    partialSpeechText = partialSpeechText,
                    bannerMessage = activeBanner,
                    onStartMic = callViewModel::startMicListening,
                    onStopMic = callViewModel::stopMicListening,
                    onMicDenied = callViewModel::onMicPermissionDenied,
                    onToggleMute = callViewModel::toggleMute,
                    onSendDevText = callViewModel::sendDevUserMessage,
                    onRetryDevResponse = callViewModel::retryDevResponse,
                    onEndCall = callViewModel::endCall,
                    onSwitchToDevModeAndRetry = {
                        mainViewModel.updateMode(AppMode.FREE_DEV_MODE)
                        callViewModel.startCall(config.copy(mode = AppMode.FREE_DEV_MODE))
                    },
                    onOpenSettings = {
                        callViewModel.resetToIdle()
                        navController.popBackStack(AppRoute.Dashboard.route, inclusive = false)
                        navigateTab(AppRoute.Settings.route)
                    },
                    onViewHistory = {
                        callViewModel.resetToIdle()
                        navController.popBackStack(AppRoute.Dashboard.route, inclusive = false)
                        navigateTab(AppRoute.History.route)
                    },
                    onDoneHome = {
                        callViewModel.resetToIdle()
                        navController.popBackStack(AppRoute.Dashboard.route, inclusive = false)
                    },
                    onDismissBanner = callViewModel::dismissBanner
                )
            }

            // F. Call History
            composable(AppRoute.History.route) {
                CallHistoryScreen(
                    calls = callHistory,
                    onDeleteCall = mainViewModel::deleteCallRecord,
                    onClearAll = mainViewModel::clearAllHistory
                )
            }

            // G. Settings
            composable(AppRoute.Settings.route) {
                SettingsScreen(
                    preferences = preferences,
                    providerStatus = providerStatus,
                    isCheckingProvider = isCheckingProvider,
                    availableVoices = availableVoices,
                    optOuts = optOuts,
                    onSaveBackendConfig = mainViewModel::saveBackendConfig,
                    onLanguageChange = mainViewModel::saveDefaultLanguage,
                    onVoiceChange = mainViewModel::saveSelectedVoice,
                    onSpeechSpeedChange = mainViewModel::saveSpeechSpeed,
                    onAiDelayChange = mainViewModel::saveAiResponseDelay,
                    onSoundEffectsChange = mainViewModel::saveSoundEffects,
                    onDarkThemeChange = mainViewModel::saveDarkTheme,
                    onConsentTranscribeDefaultChange = mainViewModel::saveConsentTranscribeDefault,
                    onAddOptOut = { mainViewModel.addOptOutNumber(it) },
                    onRemoveOptOut = mainViewModel::removeOptOutNumber,
                    onDeleteAllHistory = mainViewModel::clearAllHistory
                )
            }
        }
    }
}
