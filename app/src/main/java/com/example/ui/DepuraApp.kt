package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.InstagramDeepLinkHelper
import com.example.model.AppTab
import com.example.model.AuditUiState
import com.example.model.SessionScreenState
import com.example.model.SessionSource
import com.example.ui.components.BatchProgressDialog
import com.example.ui.components.LogoutConfirmationDialog
import com.example.ui.components.ValidationModal
import com.example.ui.screens.InstagramWebLoginScreen
import com.example.ui.screens.NonFollowersListScreen
import com.example.ui.screens.SessionErrorScreen
import com.example.ui.screens.SessionSummaryScreen
import com.example.ui.screens.StepReviewScreen
import com.example.ui.screens.SyncingScreen
import com.example.ui.screens.WelcomeScreen
import com.example.viewmodel.AuditViewModel

@Composable
fun DepuraApp(
    viewModel: AuditViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val exportPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importOfficialExport(context, uri)
        }
    }

    val launchExportPicker = {
        exportPickerLauncher.launch(
            arrayOf("application/zip", "application/json", "text/html", "*/*")
        )
    }

    when (val screen = uiState.screenState) {
        SessionScreenState.Welcome -> WelcomeScreen(
            onLoginClick = viewModel::openWebLogin,
            onImportClick = launchExportPicker
        )

        SessionScreenState.WebLogin -> InstagramWebLoginScreen(
            onSessionDetected = viewModel::onWebSessionDetected,
            onClose = viewModel::closeWebLogin
        )

        is SessionScreenState.Syncing -> SyncingScreen(
            progress = screen.progress,
            onCancel = viewModel::cancelSync
        )

        is SessionScreenState.Error -> SessionErrorScreen(
            kind = screen.kind,
            onRetryLogin = viewModel::openWebLogin,
            onImportFallback = launchExportPicker,
            onBackHome = viewModel::confirmLogout
        )

        SessionScreenState.Ready -> ReadyWorkspace(
            uiState = uiState,
            viewModel = viewModel
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReadyWorkspace(
    uiState: AuditUiState,
    viewModel: AuditViewModel
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    if (uiState.activeTab != AppTab.LIST) {
        BackHandler { viewModel.selectTab(AppTab.LIST) }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
    }

    val subtitle = when (uiState.session?.source) {
        SessionSource.OFFICIAL_EXPORT -> stringResource(R.string.header_import_mode)
        else -> stringResource(R.string.header_connected_as, uiState.session?.username.orEmpty())
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            if (uiState.session?.source == SessionSource.INSTAGRAM_WEB_SESSION) {
                                IconButton(
                                    onClick = viewModel::refreshActiveSession,
                                    modifier = Modifier.testTag("header_refresh_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = stringResource(R.string.header_refresh_cd)
                                    )
                                }
                            }
                            IconButton(
                                onClick = viewModel::requestLogout,
                                modifier = Modifier.testTag("header_logout_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                                    contentDescription = stringResource(R.string.header_logout_cd)
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            },
            bottomBar = {
                if (!useNavigationRail) {
                    DepuraBottomNavigationBar(
                        activeTab = uiState.activeTab,
                        onSelectTab = viewModel::selectTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    DepuraNavigationRail(
                        activeTab = uiState.activeTab,
                        onSelectTab = viewModel::selectTab
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)

                    when (uiState.activeTab) {
                        AppTab.LIST -> NonFollowersListScreen(
                            uiState = uiState,
                            onSearchChange = viewModel::updateSearchQuery,
                            onFilterSelect = viewModel::selectFilter,
                            onToggleSelect = viewModel::toggleSelection,
                            onSelectAllVisible = viewModel::selectAllVisiblePending,
                            onClearSelection = viewModel::clearSelection,
                            onRequestRemove = viewModel::requestSingleValidation,
                            onRequestBatchReview = viewModel::requestBatchValidation,
                            onProtect = { account ->
                                viewModel.protectAccount(
                                    account,
                                    context.getString(R.string.snackbar_protected, account.username)
                                )
                            },
                            onUnprotect = { account ->
                                viewModel.unprotectAccount(
                                    account,
                                    context.getString(R.string.snackbar_unprotected, account.username)
                                )
                            },
                            onOpenProfile = { username ->
                                InstagramDeepLinkHelper.openProfile(context, username)
                            },
                            onRelogin = viewModel::openWebLogin,
                            onDismissAlert = viewModel::dismissActionAlert,
                            modifier = contentModifier
                        )

                        AppTab.REVIEW -> StepReviewScreen(
                            uiState = uiState,
                            onRequestRemove = viewModel::requestSingleValidation,
                            onProtect = { account ->
                                viewModel.protectAccount(
                                    account,
                                    context.getString(R.string.snackbar_protected, account.username)
                                )
                            },
                            onSkip = viewModel::skipAccount,
                            onRestoreSkipped = viewModel::restoreSkippedAccounts,
                            onOpenProfile = { username ->
                                InstagramDeepLinkHelper.openProfile(context, username)
                            },
                            onRelogin = viewModel::openWebLogin,
                            onDismissAlert = viewModel::dismissActionAlert,
                            modifier = contentModifier
                        )

                        AppTab.SESSION -> SessionSummaryScreen(
                            uiState = uiState,
                            onUnprotect = { account ->
                                viewModel.unprotectAccount(
                                    account,
                                    context.getString(R.string.snackbar_unprotected, account.username)
                                )
                            },
                            onOpenProfile = { username ->
                                InstagramDeepLinkHelper.openProfile(context, username)
                            },
                            onRequestLogout = viewModel::requestLogout,
                            modifier = contentModifier
                        )
                    }
                }
            }
        }
    }

    uiState.validationRequest?.let { request ->
        ValidationModal(
            request = request,
            sessionSource = uiState.session?.source ?: SessionSource.INSTAGRAM_WEB_SESSION,
            isProcessingSingle = uiState.isSingleRemovalInProgress,
            onConfirmSingle = {
                viewModel.confirmSingleValidation(
                    onOpenExternalProfile = { username ->
                        InstagramDeepLinkHelper.openProfile(context, username)
                    },
                    removedMessageTemplate = { username ->
                        context.getString(R.string.snackbar_removed, username)
                    },
                    openedMessageTemplate = { username ->
                        context.getString(R.string.snackbar_opened_and_marked, username)
                    }
                )
            },
            onConfirmBatch = {
                viewModel.confirmBatchValidation(
                    onOpenExternalProfile = { username ->
                        InstagramDeepLinkHelper.openProfile(context, username)
                    },
                    batchFinishedTemplate = { count ->
                        context.getString(R.string.snackbar_batch_done, count)
                    }
                )
            },
            onProtectInstead = { account ->
                viewModel.protectAccount(
                    account,
                    context.getString(R.string.snackbar_protected, account.username)
                )
            },
            onCancel = {
                viewModel.cancelValidation(context.getString(R.string.snackbar_cancelled))
            }
        )
    }

    uiState.batchProgress?.let { progress ->
        BatchProgressDialog(
            progress = progress,
            onStop = viewModel::stopBatchExecution
        )
    }

    if (uiState.showLogoutDialog) {
        LogoutConfirmationDialog(
            onConfirm = viewModel::confirmLogout,
            onDismiss = viewModel::cancelLogout
        )
    }
}

@Composable
private fun DepuraBottomNavigationBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp
        ) {
            NavigationBarItem(
                selected = activeTab == AppTab.LIST,
                onClick = { onSelectTab(AppTab.LIST) },
                icon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.FormatListBulleted,
                        contentDescription = stringResource(R.string.nav_list)
                    )
                },
                label = { Text(stringResource(R.string.nav_list)) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.secondary,
                    selectedTextColor = MaterialTheme.colorScheme.secondary,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                modifier = Modifier.testTag("nav_tab_list")
            )
            NavigationBarItem(
                selected = activeTab == AppTab.REVIEW,
                onClick = { onSelectTab(AppTab.REVIEW) },
                icon = {
                    Icon(
                        imageVector = if (activeTab == AppTab.REVIEW) {
                            Icons.Filled.ViewCarousel
                        } else {
                            Icons.Outlined.ViewCarousel
                        },
                        contentDescription = stringResource(R.string.nav_review)
                    )
                },
                label = { Text(stringResource(R.string.nav_review)) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.secondary,
                    selectedTextColor = MaterialTheme.colorScheme.secondary,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                modifier = Modifier.testTag("nav_tab_review")
            )
            NavigationBarItem(
                selected = activeTab == AppTab.SESSION,
                onClick = { onSelectTab(AppTab.SESSION) },
                icon = {
                    Icon(
                        imageVector = if (activeTab == AppTab.SESSION) {
                            Icons.Filled.Shield
                        } else {
                            Icons.Outlined.Shield
                        },
                        contentDescription = stringResource(R.string.nav_session)
                    )
                },
                label = { Text(stringResource(R.string.nav_session)) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.secondary,
                    selectedTextColor = MaterialTheme.colorScheme.secondary,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                modifier = Modifier.testTag("nav_tab_session")
            )
        }
    }
}

@Composable
private fun DepuraNavigationRail(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        NavigationRailItem(
            selected = activeTab == AppTab.LIST,
            onClick = { onSelectTab(AppTab.LIST) },
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.FormatListBulleted,
                    contentDescription = stringResource(R.string.nav_list)
                )
            },
            label = { Text(stringResource(R.string.nav_list)) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.secondary,
                selectedTextColor = MaterialTheme.colorScheme.secondary,
                indicatorColor = MaterialTheme.colorScheme.secondaryContainer
            ),
            modifier = Modifier.testTag("rail_tab_list")
        )
        NavigationRailItem(
            selected = activeTab == AppTab.REVIEW,
            onClick = { onSelectTab(AppTab.REVIEW) },
            icon = {
                Icon(
                    imageVector = if (activeTab == AppTab.REVIEW) {
                        Icons.Filled.ViewCarousel
                    } else {
                        Icons.Outlined.ViewCarousel
                    },
                    contentDescription = stringResource(R.string.nav_review)
                )
            },
            label = { Text(stringResource(R.string.nav_review)) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.secondary,
                selectedTextColor = MaterialTheme.colorScheme.secondary,
                indicatorColor = MaterialTheme.colorScheme.secondaryContainer
            ),
            modifier = Modifier.testTag("rail_tab_review")
        )
        NavigationRailItem(
            selected = activeTab == AppTab.SESSION,
            onClick = { onSelectTab(AppTab.SESSION) },
            icon = {
                Icon(
                    imageVector = if (activeTab == AppTab.SESSION) {
                        Icons.Filled.Shield
                    } else {
                        Icons.Outlined.Shield
                    },
                    contentDescription = stringResource(R.string.nav_session)
                )
            },
            label = { Text(stringResource(R.string.nav_session)) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.secondary,
                selectedTextColor = MaterialTheme.colorScheme.secondary,
                indicatorColor = MaterialTheme.colorScheme.secondaryContainer
            ),
            modifier = Modifier.testTag("rail_tab_session")
        )
    }
}
