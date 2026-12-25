package com.hinglishflow.android.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.hinglishflow.android.ui.screens.IntegrateScreen
import com.hinglishflow.android.ui.screens.SettingsScreen
import com.hinglishflow.android.ui.screens.TranslateScreen

private enum class Dest(val route: String, val label: String, val icon: ImageVector) {
    TRANSLATE("translate", "Translate", Icons.Rounded.AutoAwesome),
    INTEGRATE("integrate", "Integrate", Icons.Rounded.Hub),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings)
}

@Composable
fun HinglishFlowNav(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: Dest.TRANSLATE.route
    val uiState by viewModel.uiState.collectAsState()
    val config by viewModel.config.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                Dest.entries.forEach { dest ->
                    NavigationBarItem(
                        selected = currentRoute == dest.route,
                        onClick = {
                            if (currentRoute != dest.route) {
                                navController.navigate(dest.route) {
                                    popUpTo(Dest.TRANSLATE.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        icon = { Icon(dest.icon, contentDescription = dest.label) },
                        label = { Text(dest.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            NavHost(
                navController = navController,
                startDestination = Dest.TRANSLATE.route,
                enterTransition = { fadeIn(tween(180)) },
                exitTransition = { fadeOut(tween(140)) }
            ) {
                composable(Dest.TRANSLATE.route) {
                    TranslateScreen(
                        uiState = uiState,
                        maxInputLength = config.maxInputLength,
                        hapticsEnabled = config.hapticsEnabled,
                        hasAnyApiKey = config.hasAnyApiKey,
                        onInputChange = viewModel::onInputChange,
                        onToneSelected = viewModel::onToneSelected,
                        onPaste = viewModel::pasteFromClipboard,
                        onClear = viewModel::clearInput,
                        onTranslate = viewModel::translate,
                        onCopy = { viewModel.copyResult(context) },
                        onShare = { viewModel.shareResult(context) },
                        onOpenSettings = {
                            navController.navigate(Dest.SETTINGS.route) {
                                launchSingleTop = true
                            }
                        }
                    )
                }
                composable(Dest.INTEGRATE.route) {
                    IntegrateScreen(onToggleBubble = viewModel::setFloatingBubbleEnabled)
                }
                composable(Dest.SETTINGS.route) {
                    SettingsScreen(
                        currentConfig = config,
                        uiState = uiState,
                        onSave = viewModel::saveSettings,
                        onThemeSelected = viewModel::onThemeSelected,
                        onTestConnection = viewModel::testConnections,
                        onRefreshModels = viewModel::refreshModels
                    )
                }
            }
        }
    }
}
