package ru.nto.guestmanagement.mobile.ui.list

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestSummary
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.SessionStorage
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate

internal class RequestListViewModel(
    private val api: RequestsApi,
    private val session: SessionStorage,
) : ViewModel() {

    private val gate = RefreshGate()

    private var generation = 0
    private var leaving = false
    private var childOpened = false
    private var reloadPending = false

    var state: ListState by mutableStateOf(ListState())
        private set

    fun openChild(open: () -> Unit) {
        if (leaving) return
        childOpened = true
        open()
    }

    fun refreshOnResume() {
        if (childOpened) {
            childOpened = false
            reloadPending = true
        }
        refresh()
    }

    fun refresh() {
        if (leaving) return
        val requested = generation
        val filter = state.filter
        gate.launch(viewModelScope) {
            do {
                reloadPending = false
                load(filter, requested)
            } while (reloadPending && requested == generation && !leaving)
        }
    }

    fun selectFilter(filter: ListFilter) {
        if (leaving) return
        if (filter != state.filter) {
            gate.cancel()
            generation++
            state = state.copy(filter = filter, content = ListContent.Loading)
        }
        refresh()
    }

    fun logout() {
        leave(ListExit.LOGGED_OUT)
    }

    private suspend fun load(filter: ListFilter, requested: Int) {
        val code = storage(null) { session.current() }
        val result = if (code == null) ApiResult.Unauthorized else api.list(code, filter.status)
        if (requested != generation) return
        if (reloadPending && result != ApiResult.Unauthorized) return
        when (result) {
            is ApiResult.Success -> show(result.value)
            ApiResult.Unauthorized -> leave(ListExit.SESSION_EXPIRED)
            else -> showFailure()
        }
    }

    private fun show(requests: List<RequestSummary>) {
        state = state.copy(content = ListContent.Loaded(requests.map { it.toCard() }, offline = false))
    }

    private fun showFailure() {
        val content = state.content
        state = state.copy(content = if (content is ListContent.Loaded) content.copy(offline = true) else ListContent.Failed)
    }

    // Очистка кода идёт вне шлюза и завершается до навигации: экран входа не должен застать старый код.
    private fun leave(exit: ListExit) {
        if (leaving) return
        leaving = true
        generation++
        gate.cancel()
        viewModelScope.launch {
            storage(Unit) { session.clear() }
            state = state.copy(exit = exit)
        }
    }

    // Сбой хранилища экран не роняет: он равносилен отсутствию значения.
    private suspend fun <T> storage(fallback: T, action: suspend () -> T): T =
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fallback
        }
}
