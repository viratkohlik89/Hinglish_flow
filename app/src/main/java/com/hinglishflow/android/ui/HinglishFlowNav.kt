package com.hinglishflow.android.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.hinglishflow.android.ui.components.DockItem
import com.hinglishflow.android.ui.components.FloatingDock
import com.hinglishflow.android.ui.screens.IntegrateScreen
import com.hinglishflow.android.ui.screens.SettingsScreen
import com.hinglishflow.android.ui.screens.TranslateScreen
import com.hinglishflow.android.ui.theme.FlowTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private const val ROUTE_TRANSLATE = "translate"
private const val ROUTE_INTEGRATE = "integrate"
private const val ROUTE_SETTINGS = "settings"

@Composable
fun HinglishFlowNav(viewModel: MainViewModel) {
    val tokens = FlowTheme.tokens
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: ROUTE_TRANSLATE
    val snackbarHostState = remember { SnackbarHostState() }

    val dockItems = remember {
        listOf(
            DockItem(ROUTE_TRANSLATE, "Studio", Icons.Rounded.AutoAwesome),
            DockItem(ROUTE_INTEGRATE, "Apps", Icons.Rounded.GridView),
            DockItem(ROUTE_SETTINGS, "Settings", Icons.Rounded.Tune)
        )
    }

    // Collect ONLY banner messages at shell level so typing never recomposes the dock or NavHost!
    val bannerFlow = remember(viewModel) {
        viewModel.uiState.map { it.statusBanner }.distinctUntilChanged()
    }
    val bannerMsg by bannerFlow.collectAsStateWithLifecycle(initialValue = null)
    LaunchedEffect(bannerMsg) {
        val msg = bannerMsg
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.bg)
            .statusBarsPadding()
            .imePadding()
    ) {
        NavHost(
            navController = navController,
            startDestination = ROUTE_TRANSLATE,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { fadeIn(tween(150)) },
            exitTransition = { fadeOut(tween(110)) }
        ) {
            composable(ROUTE_TRANSLATE) {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val config by viewModel.config.collectAsStateWithLifecycle()
                val context = LocalContext.current

                TranslateScreen(
                    uiState = uiState,
                    maxInputLength = config.maxInputLength,
                    hapticsEnabled = config.hapticsEnabled,
                    hasAnyApiKey = config.hasAnyApiKey,
                    onInputChange = viewModel::onInputChange,
                    onToneSelected = viewModel::onToneSelected,
                    onTargetLanguageSelected = viewModel::onTargetLanguageSelected,
                    onExplainLanguageToggle = viewModel::onExplainLanguageToggle,
                    onConvertOutputTo = viewModel::convertOutputTo,
                    onToggleTheme = { viewModel.toggleQuickTheme(tokens.isDark) },
                    onPaste = viewModel::pasteFromClipboard,
                    onClear = viewModel::clearInput,
                    onTranslate = viewModel::translate,
                    onCopy = { viewModel.copyResult(context) },
                    onShare = { viewModel.shareResult(context) },
                    onOpenSettings = {
                        navController.navigate(ROUTE_SETTINGS) {
                            popUpTo(ROUTE_TRANSLATE) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }

            composable(ROUTE_INTEGRATE) {
                IntegrateScreen(onToggleBubble = viewModel::setFloatingBubbleEnabled)
            }

            composable(ROUTE_SETTINGS) {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val config by viewModel.config.collectAsStateWithLifecycle()

                SettingsScreen(
                    currentConfig = config,
                    uiState = uiState,
                    onSave = viewModel::saveSettings,
                    onThemeSelected = viewModel::onThemeSelected,
                    onClearCache = viewModel::clearCache,
                    onTestConnection = viewModel::testConnections,
                    onRefreshModels = viewModel::refreshModels
                )
            }
        }

        // Sleek toast snackbar hovering above the floating dock
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 86.dp, start = 20.dp, end = 20.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(16.dp),
                containerColor = tokens.inkButtonBg,
                contentColor = tokens.inkButtonFg
            )
        }

        // Floating Capsule Navigation Dock
        FloatingDock(
            items = dockItems,
            selectedRoute = currentRoute,
            onSelect = { target ->
                if (currentRoute != target) {
                    navController.navigate(target) {
                        popUpTo(ROUTE_TRANSLATE) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
