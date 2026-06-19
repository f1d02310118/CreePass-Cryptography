package com.razyntha.creepass.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.razyntha.creepass.AppEvent
import com.razyntha.creepass.AppViewModel
import com.razyntha.creepass.ui.components.LoadingOverlay
import com.razyntha.creepass.ui.screens.AboutScreen
import com.razyntha.creepass.ui.screens.BackupScreen
import com.razyntha.creepass.ui.screens.ChangePasswordScreen
import com.razyntha.creepass.ui.screens.CreateVaultScreen
import com.razyntha.creepass.ui.screens.EntryDetailScreen
import com.razyntha.creepass.ui.screens.EntryFormScreen
import com.razyntha.creepass.ui.screens.HistoryScreen
import com.razyntha.creepass.ui.screens.MainShellScreen
import com.razyntha.creepass.ui.screens.RecycleBinScreen
import com.razyntha.creepass.ui.screens.SecuritySettingsScreen
import com.razyntha.creepass.ui.screens.UnlockVaultScreen
import com.razyntha.creepass.ui.screens.VaultListScreen

@Composable
fun CreePassApp(viewModel: AppViewModel) {
    val navController = rememberNavController()
    val state by viewModel.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is AppEvent.Message -> snackbar.showSnackbar(event.text)
                AppEvent.Locked -> navController.navigate(Routes.VAULT_LIST) {
                    popUpTo(navController.graph.id) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { outerPadding ->
        Box(Modifier.fillMaxSize().padding(outerPadding)) {
            NavHost(
                navController = navController,
                startDestination = Routes.VAULT_LIST,
                enterTransition = { fadeIn(tween(200)) },
                exitTransition = { fadeOut(tween(200)) },
                popEnterTransition = { fadeIn(tween(200)) },
                popExitTransition = { fadeOut(tween(200)) }
            ) {
                composable(Routes.VAULT_LIST) {
                    VaultListScreen(
                        vaults = state.vaults,
                        viewModel = viewModel,
                        onCreate = { navController.navigate(Routes.VAULT_CREATE) },
                        onUnlock = { navController.navigate(Routes.unlock(it)) }
                    )
                }
                composable(Routes.VAULT_CREATE) {
                    CreateVaultScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onCreated = {
                            navController.navigate(Routes.MAIN) {
                                popUpTo(Routes.VAULT_LIST) { inclusive = true }
                            }
                        }
                    )
                }
                composable(
                    Routes.VAULT_UNLOCK,
                    arguments = listOf(navArgument("vaultId") { type = NavType.StringType })
                ) { backStack ->
                    val id = backStack.arguments?.getString("vaultId").orEmpty()
                    val record = state.vaults.firstOrNull { it.id == id }
                    if (record != null) {
                        UnlockVaultScreen(
                            record = record,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onUnlocked = {
                                navController.navigate(Routes.MAIN) {
                                    popUpTo(Routes.VAULT_LIST) { inclusive = true }
                                }
                            }
                        )
                    } else {
                        LaunchedEffect(id) { navController.popBackStack() }
                    }
                }
                composable(Routes.MAIN) {
                    ProtectedRoute(state.activeVault != null, onLocked = viewModel::lockNow) {
                        MainShellScreen(
                            state = state,
                            viewModel = viewModel,
                            onEntry = { navController.navigate(Routes.entryDetail(it)) },
                            onCreateEntry = { navController.navigate(Routes.ENTRY_CREATE) },
                            onSecurity = { navController.navigate(Routes.SECURITY) },
                            onBackup = { navController.navigate(Routes.BACKUP) },
                            onAbout = { navController.navigate(Routes.ABOUT) },
                            onRecycleBin = { navController.navigate(Routes.RECYCLE_BIN) }
                        )
                    }
                }
                composable(
                    Routes.ENTRY_DETAIL,
                    arguments = listOf(navArgument("entryId") { type = NavType.StringType })
                ) { backStack ->
                    val entryId = backStack.arguments?.getString("entryId").orEmpty()
                    ProtectedRoute(state.activeVault != null, viewModel::lockNow) {
                        EntryDetailScreen(
                            entryId,
                            state,
                            viewModel,
                            onBack = { navController.popBackStack() },
                            onEdit = { navController.navigate(Routes.entryEdit(entryId)) },
                            onHistory = { navController.navigate(Routes.history(entryId)) }
                        )
                    }
                }
                composable(Routes.ENTRY_CREATE) {
                    ProtectedRoute(state.activeVault != null, viewModel::lockNow) {
                        EntryFormScreen(
                            entryId = null,
                            state = state,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onSaved = { id ->
                                navController.navigate(Routes.entryDetail(id)) {
                                    popUpTo(Routes.ENTRY_CREATE) { inclusive = true }
                                }
                            }
                        )
                    }
                }
                composable(
                    Routes.ENTRY_EDIT,
                    arguments = listOf(navArgument("entryId") { type = NavType.StringType })
                ) { backStack ->
                    val entryId = backStack.arguments?.getString("entryId")
                    ProtectedRoute(state.activeVault != null, viewModel::lockNow) {
                        EntryFormScreen(
                            entryId = entryId,
                            state = state,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onSaved = { navController.popBackStack() }
                        )
                    }
                }
                composable(
                    Routes.HISTORY,
                    arguments = listOf(navArgument("entryId") { type = NavType.StringType })
                ) { backStack ->
                    val entryId = backStack.arguments?.getString("entryId").orEmpty()
                    HistoryScreen(entryId, state, viewModel) { navController.popBackStack() }
                }
                composable(Routes.RECYCLE_BIN) {
                    RecycleBinScreen(state, viewModel) { navController.popBackStack() }
                }
                composable(Routes.SECURITY) {
                    SecuritySettingsScreen(
                        viewModel,
                        onBack = { navController.popBackStack() },
                        onChangePassword = { navController.navigate(Routes.CHANGE_PASSWORD) }
                    )
                }
                composable(Routes.CHANGE_PASSWORD) {
                    ChangePasswordScreen(
                        viewModel,
                        onBack = { navController.popBackStack() },
                        onChanged = { navController.popBackStack() }
                    )
                }
                composable(Routes.BACKUP) { BackupScreen(viewModel) { navController.popBackStack() } }
                composable(Routes.ABOUT) { AboutScreen { navController.popBackStack() } }
            }
            LoadingOverlay(state.busy)
        }
    }
}

@Composable
private fun ProtectedRoute(unlocked: Boolean, onLocked: () -> Unit, content: @Composable () -> Unit) {
    if (unlocked) content() else LaunchedEffect(Unit) { onLocked() }
}
