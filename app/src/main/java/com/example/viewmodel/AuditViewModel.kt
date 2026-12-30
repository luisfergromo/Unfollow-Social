package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.InstagramExportParser
import com.example.data.InstagramSessionClient
import com.example.data.RateLimitException
import com.example.data.SessionExpiredException
import com.example.data.UnfollowResult
import com.example.model.AccountStatus
import com.example.model.ActionAlert
import com.example.model.AppTab
import com.example.model.AuditUiState
import com.example.model.BatchProgress
import com.example.model.InstagramAccount
import com.example.model.InstagramSession
import com.example.model.ListFilter
import com.example.model.SessionErrorKind
import com.example.model.SessionScreenState
import com.example.model.SessionSource
import com.example.model.SyncPhase
import com.example.model.SyncProgress
import com.example.model.ValidationRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AuditViewModel(
    private val sessionClient: InstagramSessionClient = InstagramSessionClient(),
    private val exportParser: InstagramExportParser = InstagramExportParser()
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuditUiState())
    val uiState: StateFlow<AuditUiState> = _uiState.asStateFlow()

    private var syncJob: Job? = null
    private var batchJob: Job? = null

    fun openWebLogin() {
        _uiState.update {
            it.copy(
                screenState = SessionScreenState.WebLogin,
                actionAlert = null
            )
        }
    }

    fun closeWebLogin() {
        _uiState.update { state ->
            val fallback = if (state.session != null && state.accounts.isNotEmpty()) {
                SessionScreenState.Ready
            } else {
                SessionScreenState.Welcome
            }
            state.copy(screenState = fallback)
        }
    }

    fun onWebSessionDetected(userAgent: String): Boolean {
        val currentState = _uiState.value.screenState
        if (currentState !is SessionScreenState.WebLogin) return false

        val session = sessionClient.extractActiveSession(userAgent) ?: return false
        startInstagramSync(session)
        return true
    }

    fun refreshActiveSession() {
        val session = _uiState.value.session ?: return
        if (session.source != SessionSource.INSTAGRAM_WEB_SESSION) return
        val freshSession = sessionClient.extractActiveSession(session.userAgent) ?: session
        startInstagramSync(freshSession)
    }

    private fun startInstagramSync(baseSession: InstagramSession) {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    screenState = SessionScreenState.Syncing(SyncProgress(phase = SyncPhase.PROFILE)),
                    actionAlert = null,
                    validationRequest = null,
                    selectedIds = emptySet()
                )
            }

            try {
                val profile = sessionClient.fetchCurrentProfile(baseSession)
                val hydratedSession = baseSession.copy(
                    username = profile.username,
                    fullName = profile.fullName,
                    avatarUrl = profile.avatarUrl
                )

                _uiState.update {
                    it.copy(
                        session = hydratedSession,
                        screenState = SessionScreenState.Syncing(
                            SyncProgress(phase = SyncPhase.FOLLOWING, followingCount = 0, followersCount = 0)
                        )
                    )
                }

                val following = sessionClient.fetchFollowing(hydratedSession) { count ->
                    _uiState.update { state ->
                        if (state.screenState is SessionScreenState.Syncing) {
                            state.copy(
                                screenState = SessionScreenState.Syncing(
                                    state.screenState.progress.copy(
                                        phase = SyncPhase.FOLLOWING,
                                        followingCount = count
                                    )
                                )
                            )
                        } else {
                            state
                        }
                    }
                }

                val followers = sessionClient.fetchFollowers(hydratedSession) { count ->
                    _uiState.update { state ->
                        if (state.screenState is SessionScreenState.Syncing) {
                            state.copy(
                                screenState = SessionScreenState.Syncing(
                                    state.screenState.progress.copy(
                                        phase = SyncPhase.FOLLOWERS,
                                        followingCount = following.size,
                                        followersCount = count
                                    )
                                )
                            )
                        } else {
                            state
                        }
                    }
                }

                _uiState.update {
                    it.copy(
                        screenState = SessionScreenState.Syncing(
                            SyncProgress(
                                phase = SyncPhase.COMPARING,
                                followingCount = following.size,
                                followersCount = followers.size
                            )
                        )
                    )
                }

                val existingStatusById = _uiState.value.accounts.associate { it.id to it.status }
                val followerIds = followers.map { it.id }.toSet()
                val followerUsernames = followers.map { it.username.lowercase() }.toSet()

                val nonFollowers = following
                    .filter { account ->
                        account.id !in followerIds && account.username.lowercase() !in followerUsernames
                    }
                    .map { account ->
                        val preserved = existingStatusById[account.id]
                        if (preserved == AccountStatus.PROTECTED) {
                            account.copy(status = AccountStatus.PROTECTED)
                        } else {
                            account
                        }
                    }

                _uiState.update {
                    it.copy(
                        session = hydratedSession,
                        accounts = nonFollowers,
                        totalFollowing = following.size,
                        totalFollowers = followers.size,
                        screenState = SessionScreenState.Ready,
                        activeTab = AppTab.LIST,
                        activeFilter = ListFilter.PENDING,
                        selectedIds = emptySet()
                    )
                }
            } catch (_: CancellationException) {
                // Handled by cancelSync
            } catch (e: RateLimitException) {
                _uiState.update {
                    it.copy(screenState = SessionScreenState.Error(SessionErrorKind.RATE_LIMITED, e.message))
                }
            } catch (e: SessionExpiredException) {
                _uiState.update {
                    it.copy(screenState = SessionScreenState.Error(SessionErrorKind.SESSION_EXPIRED, e.message))
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(screenState = SessionScreenState.Error(SessionErrorKind.NETWORK, e.message))
                }
            }
        }
    }

    fun importOfficialExport(context: Context, uri: Uri) {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    screenState = SessionScreenState.Syncing(SyncProgress(phase = SyncPhase.PARSING_EXPORT)),
                    actionAlert = null,
                    validationRequest = null,
                    selectedIds = emptySet()
                )
            }

            try {
                val parsed = exportParser.parseUri(context, uri)
                if (parsed.followingCount == 0 && parsed.nonFollowers.isEmpty()) {
                    _uiState.update {
                        it.copy(screenState = SessionScreenState.Error(SessionErrorKind.IMPORT_INVALID))
                    }
                    return@launch
                }

                val exportSession = InstagramSession(
                    userId = "export",
                    username = "export",
                    fullName = "",
                    avatarUrl = null,
                    csrfToken = "",
                    cookieHeader = "",
                    userAgent = "",
                    source = SessionSource.OFFICIAL_EXPORT
                )

                _uiState.update {
                    it.copy(
                        session = exportSession,
                        accounts = parsed.nonFollowers,
                        totalFollowing = parsed.followingCount,
                        totalFollowers = parsed.followersCount,
                        screenState = SessionScreenState.Ready,
                        activeTab = AppTab.LIST,
                        activeFilter = ListFilter.PENDING,
                        selectedIds = emptySet()
                    )
                }
            } catch (_: CancellationException) {
                // Cancelled by user
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(screenState = SessionScreenState.Error(SessionErrorKind.IMPORT_INVALID, e.message))
                }
            }
        }
    }

    fun cancelSync() {
        syncJob?.cancel()
        syncJob = null
        _uiState.update { state ->
            val target = if (state.session != null && state.accounts.isNotEmpty()) {
                SessionScreenState.Ready
            } else {
                SessionScreenState.Welcome
            }
            state.copy(screenState = target)
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectFilter(filter: ListFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
    }

    fun toggleSelection(accountId: String) {
        _uiState.update { state ->
            val updated = if (accountId in state.selectedIds) {
                state.selectedIds - accountId
            } else {
                state.selectedIds + accountId
            }
            state.copy(selectedIds = updated)
        }
    }

    fun selectAllVisiblePending() {
        _uiState.update { state ->
            val selectable = state.filteredAccounts
                .filter { it.status == AccountStatus.PENDING || it.status == AccountStatus.SKIPPED }
                .map { it.id }
                .toSet()
            state.copy(selectedIds = state.selectedIds + selectable)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedIds = emptySet()) }
    }

    fun requestSingleValidation(account: InstagramAccount) {
        _uiState.update {
            it.copy(
                validationRequest = ValidationRequest.Single(account),
                actionAlert = null
            )
        }
    }

    fun requestBatchValidation() {
        val state = _uiState.value
        val targets = state.accounts.filter {
            it.id in state.selectedIds &&
                (it.status == AccountStatus.PENDING || it.status == AccountStatus.SKIPPED)
        }
        if (targets.isEmpty()) return
        _uiState.update {
            it.copy(
                validationRequest = ValidationRequest.Batch(targets),
                actionAlert = null
            )
        }
    }

    fun cancelValidation(showMessage: String? = null) {
        if (_uiState.value.isSingleRemovalInProgress) return
        _uiState.update {
            it.copy(
                validationRequest = null,
                snackbarMessage = showMessage ?: it.snackbarMessage
            )
        }
    }

    fun confirmSingleValidation(
        onOpenExternalProfile: (String) -> Unit,
        removedMessageTemplate: (String) -> String,
        openedMessageTemplate: (String) -> String
    ) {
        val request = _uiState.value.validationRequest as? ValidationRequest.Single ?: return
        val session = _uiState.value.session ?: return
        val account = request.account

        if (session.source == SessionSource.OFFICIAL_EXPORT) {
            onOpenExternalProfile(account.username)
            markAccountStatus(account.id, AccountStatus.REMOVED)
            _uiState.update {
                it.copy(
                    validationRequest = null,
                    selectedIds = it.selectedIds - account.id,
                    snackbarMessage = openedMessageTemplate(account.username)
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSingleRemovalInProgress = true) }
            when (val result = sessionClient.unfollowUser(session, account.id)) {
                UnfollowResult.Success -> {
                    markAccountStatus(account.id, AccountStatus.REMOVED)
                    _uiState.update {
                        it.copy(
                            isSingleRemovalInProgress = false,
                            validationRequest = null,
                            selectedIds = it.selectedIds - account.id,
                            snackbarMessage = removedMessageTemplate(account.username)
                        )
                    }
                }
                UnfollowResult.RateLimited -> {
                    _uiState.update {
                        it.copy(
                            isSingleRemovalInProgress = false,
                            validationRequest = null,
                            actionAlert = ActionAlert(SessionErrorKind.RATE_LIMITED, account.username)
                        )
                    }
                }
                UnfollowResult.SessionExpired -> {
                    _uiState.update {
                        it.copy(
                            isSingleRemovalInProgress = false,
                            validationRequest = null,
                            actionAlert = ActionAlert(SessionErrorKind.SESSION_EXPIRED, account.username)
                        )
                    }
                }
                is UnfollowResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            isSingleRemovalInProgress = false,
                            validationRequest = null,
                            actionAlert = ActionAlert(SessionErrorKind.NETWORK, account.username)
                        )
                    }
                }
            }
        }
    }

    fun confirmBatchValidation(
        onOpenExternalProfile: (String) -> Unit,
        batchFinishedTemplate: (Int) -> String
    ) {
        val request = _uiState.value.validationRequest as? ValidationRequest.Batch ?: return
        val session = _uiState.value.session ?: return
        val targets = request.accounts
        if (targets.isEmpty()) return

        if (session.source == SessionSource.OFFICIAL_EXPORT) {
            // For official export mode, open the first selected profile safely and guide step-by-step
            val first = targets.first()
            onOpenExternalProfile(first.username)
            markAccountStatus(first.id, AccountStatus.REMOVED)
            _uiState.update {
                it.copy(
                    validationRequest = null,
                    selectedIds = it.selectedIds - first.id,
                    activeTab = AppTab.REVIEW,
                    snackbarMessage = batchFinishedTemplate(1)
                )
            }
            return
        }

        batchJob?.cancel()
        batchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    validationRequest = null,
                    batchProgress = BatchProgress(
                        currentIndex = 1,
                        total = targets.size,
                        currentUsername = targets.first().username
                    )
                )
            }

            var removed = 0
            var failed = 0

            for ((index, account) in targets.withIndex()) {
                val stopping = _uiState.value.batchProgress?.isStopping == true
                if (stopping) break

                _uiState.update {
                    it.copy(
                        batchProgress = BatchProgress(
                            currentIndex = index + 1,
                            total = targets.size,
                            currentUsername = account.username,
                            removedCount = removed,
                            failedCount = failed
                        )
                    )
                }

                when (sessionClient.unfollowUser(session, account.id)) {
                    UnfollowResult.Success -> {
                        removed++
                        markAccountStatus(account.id, AccountStatus.REMOVED)
                        _uiState.update { it.copy(selectedIds = it.selectedIds - account.id) }
                    }
                    UnfollowResult.RateLimited -> {
                        failed++
                        _uiState.update {
                            it.copy(
                                batchProgress = null,
                                actionAlert = ActionAlert(SessionErrorKind.RATE_LIMITED, account.username)
                            )
                        }
                        return@launch
                    }
                    UnfollowResult.SessionExpired -> {
                        failed++
                        _uiState.update {
                            it.copy(
                                batchProgress = null,
                                actionAlert = ActionAlert(SessionErrorKind.SESSION_EXPIRED, account.username)
                            )
                        }
                        return@launch
                    }
                    is UnfollowResult.Failed -> {
                        failed++
                    }
                }

                if (index < targets.lastIndex) {
                    delay(BATCH_SAFETY_DELAY_MS)
                }
            }

            _uiState.update {
                it.copy(
                    batchProgress = null,
                    snackbarMessage = batchFinishedTemplate(removed)
                )
            }
        }
    }

    fun stopBatchExecution() {
        _uiState.update { state ->
            state.batchProgress?.let { progress ->
                state.copy(batchProgress = progress.copy(isStopping = true))
            } ?: state
        }
    }

    fun protectAccount(account: InstagramAccount, message: String) {
        markAccountStatus(account.id, AccountStatus.PROTECTED)
        _uiState.update {
            it.copy(
                selectedIds = it.selectedIds - account.id,
                validationRequest = if ((it.validationRequest as? ValidationRequest.Single)?.account?.id == account.id) {
                    null
                } else {
                    it.validationRequest
                },
                snackbarMessage = message
            )
        }
    }

    fun unprotectAccount(account: InstagramAccount, message: String) {
        markAccountStatus(account.id, AccountStatus.PENDING)
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun skipAccount(account: InstagramAccount) {
        markAccountStatus(account.id, AccountStatus.SKIPPED)
    }

    fun restoreSkippedAccounts() {
        _uiState.update { state ->
            state.copy(
                accounts = state.accounts.map { account ->
                    if (account.status == AccountStatus.SKIPPED) {
                        account.copy(status = AccountStatus.PENDING)
                    } else {
                        account
                    }
                }
            )
        }
    }

    fun dismissActionAlert() {
        _uiState.update { it.copy(actionAlert = null) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun requestLogout() {
        _uiState.update { it.copy(showLogoutDialog = true) }
    }

    fun cancelLogout() {
        _uiState.update { it.copy(showLogoutDialog = false) }
    }

    fun confirmLogout() {
        syncJob?.cancel()
        batchJob?.cancel()
        syncJob = null
        batchJob = null
        sessionClient.clearWebCookies()
        _uiState.value = AuditUiState(screenState = SessionScreenState.Welcome)
    }

    private fun markAccountStatus(accountId: String, newStatus: AccountStatus) {
        _uiState.update { state ->
            state.copy(
                accounts = state.accounts.map { item ->
                    if (item.id == accountId) item.copy(status = newStatus) else item
                }
            )
        }
    }

    companion object {
        private const val BATCH_SAFETY_DELAY_MS = 1350L
    }
}
