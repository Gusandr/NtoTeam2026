package ru.nto.guestmanagement.mobile.ui.details

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestDetails
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.SessionStorage
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate

internal class RequestDetailsViewModel(
    private val api: RequestsApi,
    private val session: SessionStorage,
    private val requestId: Long,
) : ViewModel() {

    private val gate = RefreshGate()

    // Номер поколения: ответ на чтение применяется, только если с момента запроса не началась отмена и экран не покидали.
    private var generation = 0
    private var leaving = false

    var state: DetailsState by mutableStateOf(DetailsState())
        private set

    init {
        viewModelScope.launch {
            storage(Unit) {
                session.code.first { it == null }
                expire()
            }
        }
    }

    fun refresh() {
        // Во время отмены детали не перечитываются: её ответ и есть самое свежее состояние заявки.
        if (leaving || state.cancelling) return
        val requested = generation
        gate.launch(viewModelScope) { load(requested) }
    }

    fun askToCancel() {
        if (state.canCancel && !state.cancelling) state = state.copy(confirming = true)
    }

    fun dismissCancel() {
        state = state.copy(confirming = false)
    }

    fun confirmCancel() {
        if (leaving || !state.confirming || !state.canCancel || state.cancelling) return
        generation++
        gate.cancel()
        state = state.copy(confirming = false, cancelling = true)
        viewModelScope.launch { cancel() }
    }

    private suspend fun load(requested: Int) {
        val result = withCode { code -> api.get(code, requestId) }
        if (requested != generation) return
        when (result) {
            is ApiResult.Success -> state = state.copy(
                content = loaded(result.value),
                confirming = state.confirming && result.value.status == RequestStatus.PENDING,
            )
            ApiResult.Unauthorized -> expire()
            else -> showLoadFailure()
        }
    }

    private fun showLoadFailure() {
        val content = state.content
        state = state.copy(content = if (content is DetailsContent.Loaded) content.copy(offline = true) else DetailsContent.Failed)
    }

    private suspend fun cancel() {
        when (val result = withCode { code -> api.cancel(code, requestId) }) {
            is ApiResult.Success -> state = state.copy(content = loaded(result.value), cancelling = false, cancelError = null)
            ApiResult.Unauthorized -> expire()
            is ApiResult.Conflict -> {
                state = state.copy(cancelling = false, cancelError = CancelError.ALREADY_REVIEWED)
                refresh()
            }
            ApiResult.Network, is ApiResult.Failure -> state = state.copy(cancelling = false, cancelError = CancelError.NO_CONNECTION)
            else -> state = state.copy(cancelling = false, cancelError = CancelError.OTHER)
        }
    }

    private fun loaded(details: RequestDetails): DetailsContent = DetailsContent.Loaded(details.toView(), offline = false)

    // Без сохранённого кода запрос невозможен: это тот же конец сессии, что и 401.
    private suspend fun <T> withCode(call: suspend (String) -> ApiResult<T>): ApiResult<T> {
        val code = storage(null) { session.current() } ?: return ApiResult.Unauthorized
        return call(code)
    }

    // Очистка кода идёт вне шлюза и завершается до навигации: экран входа не должен застать старый код.
    private fun expire() {
        if (leaving) return
        leaving = true
        generation++
        gate.cancel()
        viewModelScope.launch {
            storage(Unit) { session.clear() }
            state = state.copy(confirming = false, sessionExpired = true)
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
