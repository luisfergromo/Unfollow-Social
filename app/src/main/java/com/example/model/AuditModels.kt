package com.example.model

enum class AccountStatus {
    PENDING,
    PROTECTED,
    REMOVED,
    SKIPPED
}

enum class SessionSource {
    INSTAGRAM_WEB_SESSION,
    OFFICIAL_EXPORT
}

enum class SyncPhase {
    PROFILE,
    FOLLOWING,
    FOLLOWERS,
    COMPARING,
    PARSING_EXPORT
}

enum class ListFilter {
    PENDING,
    VERIFIED,
    PRIVATE,
    PROTECTED,
    REMOVED
}

enum class AppTab {
    LIST,
    REVIEW,
    SESSION
}

enum class SessionErrorKind {
    RATE_LIMITED,
    SESSION_EXPIRED,
    NETWORK,
    IMPORT_INVALID,
    UNKNOWN
}

data class InstagramAccount(
    val id: String,
    val username: String,
    val fullName: String = "",
    val avatarUrl: String? = null,
    val isVerified: Boolean = false,
    val isPrivate: Boolean = false,
    val status: AccountStatus = AccountStatus.PENDING
) {
    val profileUrl: String
        get() = "https://www.instagram.com/$username/"

    val displayName: String
        get() = fullName.ifBlank { username }
}

data class InstagramSession(
    val userId: String,
    val username: String,
    val fullName: String,
    val avatarUrl: String?,
    val csrfToken: String,
    val cookieHeader: String,
    val userAgent: String,
    val source: SessionSource
)

data class SyncProgress(
    val phase: SyncPhase = SyncPhase.PROFILE,
    val followingCount: Int = 0,
    val followersCount: Int = 0
)

sealed interface SessionScreenState {
    data object Welcome : SessionScreenState
    data object WebLogin : SessionScreenState
    data class Syncing(val progress: SyncProgress) : SessionScreenState
    data object Ready : SessionScreenState
    data class Error(val kind: SessionErrorKind, val detail: String? = null) : SessionScreenState
}

sealed interface ValidationRequest {
    data class Single(val account: InstagramAccount) : ValidationRequest
    data class Batch(val accounts: List<InstagramAccount>) : ValidationRequest
}

data class BatchProgress(
    val currentIndex: Int,
    val total: Int,
    val currentUsername: String,
    val removedCount: Int = 0,
    val failedCount: Int = 0,
    val isStopping: Boolean = false
)

data class ActionAlert(
    val kind: SessionErrorKind,
    val targetUsername: String? = null
)

data class AuditUiState(
    val screenState: SessionScreenState = SessionScreenState.Welcome,
    val session: InstagramSession? = null,
    val accounts: List<InstagramAccount> = emptyList(),
    val totalFollowing: Int = 0,
    val totalFollowers: Int = 0,
    val activeTab: AppTab = AppTab.LIST,
    val searchQuery: String = "",
    val activeFilter: ListFilter = ListFilter.PENDING,
    val selectedIds: Set<String> = emptySet(),
    val validationRequest: ValidationRequest? = null,
    val isSingleRemovalInProgress: Boolean = false,
    val batchProgress: BatchProgress? = null,
    val showLogoutDialog: Boolean = false,
    val actionAlert: ActionAlert? = null,
    val snackbarMessage: String? = null
) {
    val pendingAccounts: List<InstagramAccount>
        get() = accounts.filter { it.status == AccountStatus.PENDING }

    val skippedAccounts: List<InstagramAccount>
        get() = accounts.filter { it.status == AccountStatus.SKIPPED }

    val protectedAccounts: List<InstagramAccount>
        get() = accounts.filter { it.status == AccountStatus.PROTECTED }

    val removedAccounts: List<InstagramAccount>
        get() = accounts.filter { it.status == AccountStatus.REMOVED }

    val remainingToReviewCount: Int
        get() = accounts.count { it.status == AccountStatus.PENDING || it.status == AccountStatus.SKIPPED }

    val filteredAccounts: List<InstagramAccount>
        get() {
            val base = when (activeFilter) {
                ListFilter.PENDING -> accounts.filter {
                    it.status == AccountStatus.PENDING || it.status == AccountStatus.SKIPPED
                }
                ListFilter.VERIFIED -> accounts.filter {
                    it.isVerified && it.status != AccountStatus.REMOVED
                }
                ListFilter.PRIVATE -> accounts.filter {
                    it.isPrivate && it.status != AccountStatus.REMOVED
                }
                ListFilter.PROTECTED -> protectedAccounts
                ListFilter.REMOVED -> removedAccounts
            }
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) return base
            return base.filter { account ->
                account.username.lowercase().contains(q) ||
                    account.fullName.lowercase().contains(q)
            }
        }
}
