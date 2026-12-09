package ru.nto.guestmanagement.mobile.ui.form

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.CreateRequestBody
import ru.nto.guestmanagement.mobile.data.RequestDetails
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.SessionStorage
import ru.nto.guestmanagement.mobile.data.TimeProvider

internal class RequestFormViewModel(
    private val api: RequestsApi,
    private val session: SessionStorage,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    // Snapshot-состояние, а не StateFlow: поле ввода получает новое значение в том же кадре.
    var state: FormState by mutableStateOf(FormState())
        private set

    init {
        viewModelScope.launch {
            storage(Unit) {
                session.code.first { it == null }
                if (state.exit == null) state = state.copy(exit = FormExit.SESSION_EXPIRED)
            }
        }
    }

    fun onValueChange(field: FormField, value: String) {
        if (value == state.value(field)) return
        val values = state.values + (field to value)
        state = state.copy(
            values = values,
            // До первой попытки отправки ошибок нет; после неё они пересчитываются при каждой правке.
            problems = if (state.attempted) validateForm(values, timeProvider.now()).problems else state.problems,
            // Серверную ошибку сбрасывает только правка её собственного поля.
            serverErrors = state.serverErrors - field,
        )
    }

    fun submit() {
        if (state.submitting || state.exit != null) return
        val submittedValues = state.values
        when (val validation = validateForm(submittedValues, timeProvider.now())) {
            is FormValidation.Invalid ->
                state = state.copy(attempted = true, problems = validation.problems, commonError = null)
            is FormValidation.Valid -> {
                state = state.copy(attempted = true, problems = validation.problems, submitting = true)
                viewModelScope.launch { finish(send(validation.body), submittedValues) }
            }
        }
    }

    // Без сохранённого кода запрос невозможен: это тот же конец сессии, что и 401.
    private suspend fun send(body: CreateRequestBody): ApiResult<RequestDetails> {
        val code = storage(null) { session.current() } ?: return ApiResult.Unauthorized
        return api.create(code, body)
    }

    // После успеха и конца сессии признак отправки не снимается: с экрана уходят, повторный запрос невозможен.
    private suspend fun finish(result: ApiResult<RequestDetails>, submittedValues: Map<FormField, String>) {
        if (state.exit != null) return
        when (result) {
            is ApiResult.Success -> state = state.copy(exit = FormExit.CREATED)
            ApiResult.Unauthorized -> {
                // Код очищается до навигации: экран входа не должен застать старый код.
                storage(Unit) { session.clear() }
                state = state.copy(exit = FormExit.SESSION_EXPIRED)
            }
            is ApiResult.FieldErrors -> showFieldErrors(result.errors, submittedValues)
            is ApiResult.Conflict ->
                state = state.copy(submitting = false, serverErrors = emptyMap(), commonError = CommonError.DUPLICATE)
            ApiResult.Network, is ApiResult.Failure ->
                state = state.copy(submitting = false, commonError = CommonError.NO_CONNECTION)
            ApiResult.NotFound -> state = state.copy(submitting = false, commonError = CommonError.OTHER)
        }
    }

    // Ответ без единого известного поля всё равно должен быть виден пользователю — общим сообщением.
    private fun showFieldErrors(errors: Map<String, String>, submittedValues: Map<FormField, String>) {
        val known = errors.toFieldErrors()
        val currentErrors = known.filterKeys { state.values[it] == submittedValues[it] }
        state = state.copy(
            submitting = false,
            serverErrors = currentErrors,
            commonError = if (known.isEmpty()) CommonError.OTHER else null,
        )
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
