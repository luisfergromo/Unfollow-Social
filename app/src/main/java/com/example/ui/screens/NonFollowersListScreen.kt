package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AccountStatus
import com.example.model.AuditUiState
import com.example.model.InstagramAccount
import com.example.model.ListFilter
import com.example.ui.components.AccountAvatar
import com.example.ui.components.ActionAlertBanner
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.StatusPill

@Composable
fun NonFollowersListScreen(
    uiState: AuditUiState,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (ListFilter) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAllVisible: () -> Unit,
    onClearSelection: () -> Unit,
    onRequestRemove: (InstagramAccount) -> Unit,
    onRequestBatchReview: () -> Unit,
    onProtect: (InstagramAccount) -> Unit,
    onUnprotect: (InstagramAccount) -> Unit,
    onOpenProfile: (String) -> Unit,
    onRelogin: () -> Unit,
    onDismissAlert: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleAccounts = uiState.filteredAccounts

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = if (uiState.selectedIds.isNotEmpty()) 104.dp else 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "kpi_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        label = stringResource(R.string.kpi_non_followers),
                        value = uiState.remainingToReviewCount,
                        accentColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = stringResource(R.string.kpi_protected),
                        value = uiState.protectedAccounts.size,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = stringResource(R.string.kpi_removed),
                        value = uiState.removedAccounts.size,
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (uiState.actionAlert != null) {
                item(key = "alert_banner") {
                    ActionAlertBanner(
                        alert = uiState.actionAlert,
                        onOpenProfile = onOpenProfile,
                        onRelogin = onRelogin,
                        onDismiss = onDismissAlert
                    )
                }
            }

            item(key = "search_bar") {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_accounts_input"),
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_placeholder),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.testTag("clear_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.search_clear_cd)
                                )
                            }
                        }
                    },
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.secondary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            }

            item(key = "filter_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChipItem(
                        label = stringResource(R.string.filter_pending),
                        selected = uiState.activeFilter == ListFilter.PENDING,
                        onClick = { onFilterSelect(ListFilter.PENDING) },
                        tag = "filter_pending"
                    )
                    FilterChipItem(
                        label = stringResource(R.string.filter_verified),
                        selected = uiState.activeFilter == ListFilter.VERIFIED,
                        onClick = { onFilterSelect(ListFilter.VERIFIED) },
                        tag = "filter_verified"
                    )
                    FilterChipItem(
                        label = stringResource(R.string.filter_private),
                        selected = uiState.activeFilter == ListFilter.PRIVATE,
                        onClick = { onFilterSelect(ListFilter.PRIVATE) },
                        tag = "filter_private"
                    )
                    FilterChipItem(
                        label = stringResource(R.string.filter_protected),
                        selected = uiState.activeFilter == ListFilter.PROTECTED,
                        onClick = { onFilterSelect(ListFilter.PROTECTED) },
                        tag = "filter_protected"
                    )
                    FilterChipItem(
                        label = stringResource(R.string.filter_removed),
                        selected = uiState.activeFilter == ListFilter.REMOVED,
                        onClick = { onFilterSelect(ListFilter.REMOVED) },
                        tag = "filter_removed"
                    )
                }
            }

            if (visibleAccounts.isNotEmpty() &&
                (uiState.activeFilter == ListFilter.PENDING ||
                    uiState.activeFilter == ListFilter.VERIFIED ||
                    uiState.activeFilter == ListFilter.PRIVATE)
            ) {
                item(key = "selection_helper") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${visibleAccounts.size} cuentas",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onSelectAllVisible,
                            modifier = Modifier.testTag("select_all_visible_button")
                        ) {
                            Text(
                                text = stringResource(R.string.batch_select_all),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            if (visibleAccounts.isEmpty()) {
                item(key = "empty_list") {
                    EmptyFilterState(hasQuery = uiState.searchQuery.isNotBlank())
                }
            } else {
                items(
                    items = visibleAccounts,
                    key = { it.id }
                ) { account ->
                    AccountListCard(
                        account = account,
                        isSelected = account.id in uiState.selectedIds,
                        onToggleSelect = { onToggleSelect(account.id) },
                        onRequestRemove = { onRequestRemove(account) },
                        onProtect = { onProtect(account) },
                        onUnprotect = { onUnprotect(account) },
                        onOpenProfile = { onOpenProfile(account.username) }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.selectedIds.isNotEmpty(),
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("batch_action_bar"),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onClearSelection,
                        modifier = Modifier.testTag("batch_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.batch_clear_cd),
                            tint = MaterialTheme.colorScheme.surface
                        )
                    }
                    Text(
                        text = stringResource(R.string.batch_selected_count, uiState.selectedIds.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onRequestBatchReview,
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("batch_review_button")
                    ) {
                        Text(
                            text = stringResource(R.string.batch_review_cta),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = label, style = MaterialTheme.typography.labelMedium) },
        modifier = Modifier.testTag(tag),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
        )
    )
}

@Composable
private fun AccountListCard(
    account: InstagramAccount,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onRequestRemove: () -> Unit,
    onProtect: () -> Unit,
    onUnprotect: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val canSelect = account.status == AccountStatus.PENDING || account.status == AccountStatus.SKIPPED
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("account_card_${account.username}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canSelect) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelect() },
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorScheme.secondary
                        ),
                        modifier = Modifier.testTag("select_account_${account.username}")
                    )
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }

                AccountAvatar(account = account, size = 46.dp)

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "@${account.username}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (account.isVerified) {
                            Icon(
                                imageVector = Icons.Filled.Verified,
                                contentDescription = stringResource(R.string.account_verified_cd),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    if (account.fullName.isNotBlank()) {
                        Text(
                            text = account.fullName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (account.isPrivate) {
                            StatusPill(
                                text = stringResource(R.string.account_private_badge),
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        when (account.status) {
                            AccountStatus.PROTECTED -> StatusPill(
                                text = stringResource(R.string.account_protected_badge),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            AccountStatus.REMOVED -> StatusPill(
                                text = stringResource(R.string.account_removed_badge),
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            AccountStatus.SKIPPED -> StatusPill(
                                text = stringResource(R.string.account_skipped_badge),
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AccountStatus.PENDING -> Unit
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(
                    onClick = onOpenProfile,
                    modifier = Modifier.testTag("open_ig_${account.username}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = stringResource(R.string.account_open_ig_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                when (account.status) {
                    AccountStatus.PROTECTED -> {
                        TextButton(
                            onClick = onUnprotect,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("unprotect_${account.username}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.account_action_unprotect),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    AccountStatus.REMOVED -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.account_removed_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    AccountStatus.PENDING, AccountStatus.SKIPPED -> {
                        IconButton(
                            onClick = onProtect,
                            modifier = Modifier.testTag("protect_${account.username}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = stringResource(R.string.account_action_protect),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Button(
                            onClick = onRequestRemove,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("remove_btn_${account.username}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PersonRemove,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.account_action_remove),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyFilterState(hasQuery: Boolean) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (hasQuery) Icons.Outlined.Search else Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = if (hasQuery) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = stringResource(if (hasQuery) R.string.empty_search_title else R.string.empty_pending_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(if (hasQuery) R.string.empty_search_desc else R.string.empty_pending_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
