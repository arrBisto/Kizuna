package com.kizuna.agent.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizuna.agent.state.KizunaRoute
import com.kizuna.agent.state.KizunaViewModel
import com.kizuna.agent.ui.avatar.AvatarScreen
import com.kizuna.agent.ui.chat.ChatScreen
import com.kizuna.agent.ui.home.LauncherGrid
import com.kizuna.agent.ui.screens.BotCreatorScreen
import com.kizuna.agent.ui.screens.BotsSwarmScreen
import com.kizuna.agent.ui.screens.LabScreen
import com.kizuna.agent.ui.screens.LuaIdeScreen
import com.kizuna.agent.ui.screens.OnlineModelsScreen
import com.kizuna.agent.ui.screens.ProjectsScreen
import com.kizuna.agent.ui.screens.RagMemoryScreen
import com.kizuna.agent.ui.screens.ReaCraftScreen
import com.kizuna.agent.ui.screens.SettingsScreen
import com.kizuna.agent.ui.screens.SkillsScreen
import com.kizuna.agent.ui.screens.TerminalScreen
import com.kizuna.agent.ui.screens.VaultGitHubScreen
import com.kizuna.agent.ui.sleep.SleepScreen
import com.kizuna.agent.ui.splash.SplashScreen
import com.kizuna.agent.ui.theme.KizunaOledNeonTheme
import com.kizuna.agent.ui.theme.KizunaVisualConfig
import com.kizuna.agent.ui.wizard.FirstBootWizardScreen

@Composable
fun KizunaAppRoot(viewModel: KizunaViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val view = LocalView.current

    DisposableEffect(state.keepScreenAwake) {
        view.keepScreenOn = state.keepScreenAwake
        onDispose { view.keepScreenOn = false }
    }

    val customPrimary = state.customPrimaryArgb?.let { Color(it.toInt()) }
    val customSecondary = state.customSecondaryArgb?.let { Color(it.toInt()) }
    val visuals = remember(
        state.glassOpacity,
        state.glowIntensity,
        state.auroraIntensity,
        state.showBackdropGrid,
        state.compactChatMode
    ) {
        KizunaVisualConfig(
            glassOpacity = state.glassOpacity,
            glowIntensity = state.glowIntensity,
            auroraIntensity = state.auroraIntensity,
            showGrid = state.showBackdropGrid,
            compactChat = state.compactChatMode
        )
    }

    KizunaOledNeonTheme(
        accentPreset = state.accentPreset,
        customPrimary = customPrimary,
        customSecondary = customSecondary,
        visualConfig = visuals
    ) {
        if (state.route != KizunaRoute.SPLASH &&
            state.route != KizunaRoute.LAUNCHER &&
            state.route != KizunaRoute.WIZARD
        ) {
            BackHandler {
                viewModel.navigate(KizunaRoute.LAUNCHER)
            }
        }

        Crossfade(
            targetState = state.route,
            animationSpec = tween(320),
            label = "kizuna_route"
        ) { route ->
            when (route) {
                KizunaRoute.SPLASH -> SplashScreen(
                    onEnter = {
                        viewModel.navigate(
                            if (state.setupComplete) KizunaRoute.LAUNCHER else KizunaRoute.WIZARD
                        )
                    }
                )

                KizunaRoute.WIZARD -> FirstBootWizardScreen(
                    state = state,
                    onStartSetup = { viewModel.runFirstBootWizard() },
                    onSkipToLauncher = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )

                KizunaRoute.LAUNCHER -> LauncherGrid(
                    state = state,
                    onNavigate = { viewModel.navigate(it) },
                    onSleepClick = { viewModel.navigate(KizunaRoute.SLEEP) }
                )

                KizunaRoute.CHAT -> {
                    val modelCatalog = remember(
                        state.onlineModels,
                        state.allowUncensoredModels,
                        state.discoveredOfflineModels
                    ) {
                        viewModel.buildChatModelCatalog()
                    }
                    ChatScreen(
                        state = state,
                        modelCatalog = modelCatalog,
                        onSelectModel = { viewModel.selectChatModel(it) },
                        onSelectReasoning = { viewModel.setReasoningEffort(it) },
                        onSend = { viewModel.sendChat(it) },
                        onToggleMic = { viewModel.toggleDuplexMicLock() },
                        onNavigate = { viewModel.navigate(it) },
                        onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                    )
                }

                KizunaRoute.AVATAR -> {
                    val modelCatalog = remember(
                        state.onlineModels,
                        state.allowUncensoredModels,
                        state.discoveredOfflineModels
                    ) {
                        viewModel.buildChatModelCatalog()
                    }
                    AvatarScreen(
                        state = state,
                        modelCatalog = modelCatalog,
                        onSelectModel = { viewModel.selectChatModel(it) },
                        onOpenApiModels = { viewModel.navigate(KizunaRoute.API_MODELS) },
                        onToggleNsfwMode = { viewModel.toggleAvatarNsfwMode() },
                        onSelectEmotion = { viewModel.setAvatarEmotion(it) },
                        onSelectPersonality = { viewModel.setAvatarPersonality(it) },
                        onUnfilteredChange = { viewModel.setUnfilteredSlider(it) },
                        onToggleAutoSpeak = { viewModel.toggleAutoSpeakReplies() },
                        onVoicePitchChange = { viewModel.setAvatarVoicePitch(it) },
                        onVoiceRateChange = { viewModel.setAvatarVoiceRate(it) },
                        onLipSyncSensitivityChange = { viewModel.setAvatarLipSyncSensitivity(it) },
                        onToggleShowHalo = { viewModel.toggleAvatarShowHalo() },
                        onToggleShowEqualizer = { viewModel.toggleAvatarShowEqualizer() },
                        onToggleBreathing = { viewModel.toggleAvatarBreathing() },
                        onToggleKeepAwake = { viewModel.toggleKeepScreenAwake() },
                        onSoulAxisChange = { axis, value -> viewModel.setSoulAxis(axis, value) },
                        onSetPttActive = { viewModel.setAvatarPttActive(it) },
                        onToggleOpenConvo = { viewModel.toggleAvatarOpenConvo() },
                        onStatusChange = { viewModel.setAvatarStatus(it) },
                        onSubmitVoiceTurn = { text, onDone -> viewModel.submitVoiceTurn(text, onDone) },
                        onTestLipSync = { viewModel.triggerLipSyncDemo() },
                        onStopLipSync = { viewModel.stopLipSync() },
                        onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                    )
                }

                KizunaRoute.BOTS_SWARM -> BotsSwarmScreen(
                    state = state,
                    onToggleBot = { viewModel.toggleBot(it) },
                    onAddBot = { name, role, model, online -> viewModel.addBot(name, role, model, online) },
                    onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )

                KizunaRoute.BOT_CREATOR -> BotCreatorScreen(
                    state = state,
                    onCreateBot = { name, role, model, online, personality, prompt ->
                        viewModel.addCustomBot(name, role, model, online, personality, prompt)
                    },
                    onSelectActiveBot = { viewModel.selectActiveBot(it) },
                    onUseInChat = { id ->
                        viewModel.selectActiveBot(id)
                        viewModel.navigate(KizunaRoute.CHAT)
                    },
                    onToggleBot = { viewModel.toggleBot(it) },
                    onDeleteBot = { viewModel.deleteBot(it) },
                    onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )

                KizunaRoute.PROJECTS -> ProjectsScreen(
                    state = state,
                    onCreateLocal = { name, kind, desc -> viewModel.createLocalProject(name, kind, desc) },
                    onCloneGitHub = { url, branch, desc -> viewModel.cloneGitHubProject(url, branch, desc) },
                    onSyncProject = { viewModel.syncProject(it) },
                    onOpenTerminal = { viewModel.openProjectInTerminal(it) },
                    onOpenChat = { viewModel.openProjectInChat(it) },
                    onDeleteProject = { viewModel.deleteProject(it) },
                    onDismissStatus = { viewModel.clearProjectStatus() },
                    onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )

                KizunaRoute.TERMINAL -> TerminalScreen(
                    state = state,
                    onSelectContainer = { viewModel.selectContainer(it) },
                    onToggleSandboxNetwork = { viewModel.toggleSandboxNetwork() },
                    onExecCommand = { viewModel.execTerminal(it) },
                    onOpenWizard = { viewModel.navigate(KizunaRoute.WIZARD) },
                    onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )

                KizunaRoute.SKILLS -> SkillsScreen(
                    state = state,
                    onToggleSkill = { viewModel.toggleSkill(it) },
                    onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )

                KizunaRoute.LUA_PLUGINS -> LuaIdeScreen(
                    state = state,
                    plugins = viewModel.allPlugins(),
                    onEvalLua = { viewModel.evalLua(it) },
                    onTogglePlugin = { viewModel.togglePlugin(it) },
                    onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )

                KizunaRoute.RAG_MEMORY -> RagMemoryScreen(
                    state = state,
                    onSearchRag = { q, mask -> viewModel.searchRag(q, mask) },
                    onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )

                KizunaRoute.VAULT_GITHUB -> VaultGitHubScreen(
                    state = state,
                    onStoreSecret = { alias, secret, pin -> viewModel.storeVaultAlias(alias, secret, pin) },
                    onStartGitHubOAuth = { viewModel.startGitHubOAuth(it) },
                    onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )

                KizunaRoute.REA_CRAFT -> ReaCraftScreen(
                    state = state,
                    onRunElf = { viewModel.runReaElf(it) },
                    onRunHex = { viewModel.runReaHex(it) },
                    onRunMcpCheck = { viewModel.runReaMcpCheck(it) },
                    onCompareImages = { ref, cand, refName, candName ->
                        viewModel.compareCraftImages(ref, cand, refName, candName)
                    },
                    onOpenLab = { viewModel.navigate(KizunaRoute.SENSES_LAB) },
                    onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )

                KizunaRoute.API_MODELS -> OnlineModelsScreen(
                    state = state,
                    onAddModel = { provider, name, modelId, url, key, budget ->
                        viewModel.addOnlineModel(provider, name, modelId, url, key, budget)
                    },
                    onToggleAutoFailover = { viewModel.toggleAutoFailover() },
                    onSelectActive = { viewModel.selectActiveOnlineModel(it) },
                    onToggleEnabled = { viewModel.toggleOnlineModelEnabled(it) },
                    onMovePriority = { id, delta -> viewModel.moveOnlineModelPriority(id, delta) },
                    onTriggerFailover = { viewModel.triggerOnlineFailover(it) },
                    onResetModelTokens = { viewModel.resetOnlineModelTokens(it) },
                    onResetAllTokens = { viewModel.resetAllOnlineTokens() },
                    onDeleteModel = { viewModel.deleteOnlineModel(it) },
                    onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )

                KizunaRoute.SENSES_LAB -> LabScreen(
                    state = state,
                    onRunMath = { viewModel.runLabMath(it) },
                    onRunElf = { viewModel.runLabElf(it) },
                    onRunHex = { viewModel.runLabHex(it) },
                    onRunNet = { viewModel.runLabNet() },
                    onToggleMic = { viewModel.toggleDuplexMicLock() },
                    onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )

                KizunaRoute.SETTINGS -> SettingsScreen(
                    state = state,
                    onSelectPreset = { viewModel.setAccentPreset(it) },
                    onCustomColorChange = { p, s -> viewModel.setCustomAccentColors(p, s) },
                    onGlassOpacityChange = { viewModel.setGlassOpacity(it) },
                    onGlowIntensityChange = { viewModel.setGlowIntensity(it) },
                    onAuroraIntensityChange = { viewModel.setAuroraIntensity(it) },
                    onToggleGrid = { viewModel.toggleBackdropGrid() },
                    onToggleCompactChat = { viewModel.toggleCompactChatMode() },
                    onToggleModeBadges = { viewModel.toggleShowModeBadges() },
                    onReasoningChange = { viewModel.setReasoningEffort(it) },
                    onContextWindowChange = { viewModel.setContextWindow(it) },
                    onTemperatureChange = { viewModel.setTemperature(it) },
                    onMaxTokensChange = { viewModel.setMaxOutputTokens(it) },
                    onGpuLayersChange = { viewModel.setGpuLayers(it) },
                    onUnfilteredChange = { viewModel.setUnfilteredSlider(it) },
                    onToggleAutoFailover = { viewModel.toggleAutoFailover() },
                    onToggleAllowUncensored = { viewModel.toggleAllowUncensoredModels() },
                    onToggleAutoSpeak = { viewModel.toggleAutoSpeakReplies() },
                    onToggleKeepAwake = { viewModel.toggleKeepScreenAwake() },
                    onToggleSandboxNetwork = { viewModel.toggleSandboxNetwork() },
                    onSoulAxisChange = { axis, value -> viewModel.setSoulAxis(axis, value) },
                    onResetSoul = { viewModel.resetSoulMatrix() },
                    onResetAllSettings = { viewModel.resetThemeAndSettings() },
                    onTriggerSleep = { viewModel.startSleepRitual() },
                    onLinkOfflineFolder = { viewModel.linkOfflineModelsFolder(it) },
                    onRescanOfflineFolder = { viewModel.rescanOfflineModelsFolder() },
                    onClearOfflineFolder = { viewModel.clearOfflineModelsFolder() },
                    onSyncEccRepo = { viewModel.syncEccRepo() },
                    onToggleEccAgent = { viewModel.toggleEccAgent(it) },
                    onAddEccToProjects = { viewModel.addEccToProjects() },
                    onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )

                KizunaRoute.SLEEP -> SleepScreen(
                    state = state,
                    onBeginSleep = { viewModel.startSleepRitual() },
                    onHomeClick = { viewModel.navigate(KizunaRoute.LAUNCHER) }
                )
            }
        }
    }
}
