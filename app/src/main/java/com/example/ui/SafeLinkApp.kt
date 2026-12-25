package com.example.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.components.QrScannerSheet
import com.example.ui.localization.appString
import com.example.ui.screens.GuideSettingsScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ResultScreen
import com.example.ui.theme.SafeLinkTheme
import com.example.viewmodel.SafeLinkUiState
import com.example.viewmodel.SafeLinkViewModel

object SafeLinkRoutes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val GUIDE = "guide"
    const val RESULT = "result"
}

private data class BottomNavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val bottomTabs = listOf(
    BottomNavTab(
        route = SafeLinkRoutes.HOME,
        labelRes = R.string.nav_scan,
        selectedIcon = Icons.Filled.Shield,
        unselectedIcon = Icons.Outlined.Shield,
        testTag = "nav_tab_scan"
    ),
    BottomNavTab(
        route = SafeLinkRoutes.HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Filled.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_tab_history"
    ),
    BottomNavTab(
        route = SafeLinkRoutes.GUIDE,
        labelRes = R.string.nav_guide,
        selectedIcon = Icons.Filled.MenuBook,
        unselectedIcon = Icons.Outlined.MenuBook,
        testTag = "nav_tab_guide"
    )
)

@Composable
fun SafeLinkApp(
    uiState: SafeLinkUiState,
    viewModel: SafeLinkViewModel
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: SafeLinkRoutes.HOME
    val showBottomBar = currentRoute != SafeLinkRoutes.RESULT
    val isCurrentlyDark = SafeLinkTheme.colors.isDark

    if (uiState.isQrSheetVisible) {
        QrScannerSheet(
            onDismiss = { viewModel.setQrSheetVisible(false) },
            onInspectPayload = { payload ->
                if (viewModel.inspectQrPayload(payload)) {
                    navController.navigate(SafeLinkRoutes.RESULT) {
                        launchSingleTop = true
                    }
                }
            }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    bottomTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = appString(tab.labelRes)
                                )
                            },
                            label = {
                                Text(
                                    text = appString(tab.labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = SafeLinkRoutes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(SafeLinkRoutes.HOME) {
                HomeScreen(
                    uiState = uiState,
                    onInputChanged = viewModel::onInputTextChanged,
                    onClearInput = viewModel::onClearInput,
                    onAnalyzeClick = {
                        if (viewModel.analyzeCurrentInput()) {
                            navController.navigate(SafeLinkRoutes.RESULT) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onInspectQrClick = { viewModel.setQrSheetVisible(true) },
                    onSelectLanguage = viewModel::setLanguage,
                    onToggleTheme = { viewModel.toggleLightDark(isCurrentlyDark) }
                )
            }

            composable(SafeLinkRoutes.RESULT) {
                val activeResult = uiState.activeResult
                if (activeResult != null) {
                    ResultScreen(
                        result = activeResult,
                        language = uiState.language,
                        uiState = uiState,
                        onSelectLanguage = viewModel::setLanguage,
                        onRequestAiDeepScan = viewModel::requestAiDeepScan,
                        onConfirmAiDeepScan = viewModel::confirmAiDeepScan,
                        onDismissAiConsent = viewModel::dismissAiConsentDialog,
                        onSelectDebugPreviewMode = viewModel::setDebugPreviewMode,
                        onBack = { navController.popBackStack() }
                    )
                } else {
                    HomeScreen(
                        uiState = uiState,
                        onInputChanged = viewModel::onInputTextChanged,
                        onClearInput = viewModel::onClearInput,
                        onAnalyzeClick = {
                            if (viewModel.analyzeCurrentInput()) {
                                navController.navigate(SafeLinkRoutes.RESULT) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onInspectQrClick = { viewModel.setQrSheetVisible(true) },
                        onSelectLanguage = viewModel::setLanguage,
                        onToggleTheme = { viewModel.toggleLightDark(isCurrentlyDark) }
                    )
                }
            }

            composable(SafeLinkRoutes.HISTORY) {
                HistoryScreen(
                    uiState = uiState,
                    onSelectFilter = viewModel::onHistoryFilterSelected,
                    onOpenRecord = { record ->
                        viewModel.openHistoryRecord(record)
                        navController.navigate(SafeLinkRoutes.RESULT) {
                            launchSingleTop = true
                        }
                    },
                    onDeleteRecord = viewModel::deleteHistoryRecord,
                    onClearAll = viewModel::clearAllHistory
                )
            }

            composable(SafeLinkRoutes.GUIDE) {
                GuideSettingsScreen(
                    uiState = uiState,
                    onSelectLanguage = viewModel::setLanguage,
                    onSelectThemeMode = viewModel::setThemeMode
                )
            }
        }
    }
}
