package tab.aid.app.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tab.aid.app.ui.failureState
import tab.aid.app.ui.runCatchingCancellable
import tab.aid.core.AccountPage
import tab.aid.core.AccountRepository
import tab.aid.core.AceFailure
import tab.aid.core.FailureKind
import tab.aid.core.PageSection

class AccountPageViewModel(
    private val repository: AccountRepository,
    private val page: AccountPage,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val sections: List<PageSection> = emptyList(),
        val errorKind: FailureKind? = null,
        val errorDetail: String? = null,
        val sessionEnded: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
    }

    fun load() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _state.value = UiState()
            _state.value = runCatchingCancellable { repository.page(page) }.fold(
                onSuccess = { UiState(loading = false, sections = it) },
                onFailure = {
                    val (kind, detail) = failureState(it)
                    UiState(
                        loading = false,
                        errorKind = kind,
                        errorDetail = detail,
                        sessionEnded = it is AceFailure.SessionExpired,
                    )
                },
            )
        }
    }
}
