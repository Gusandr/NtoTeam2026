package ru.nto.guestmanagement.mobile.ui.login

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.SessionStorage

internal class LoginViewModel(
    private val api: RequestsApi,
    private val session: SessionStorage,
    sessionExpired: Boolean,
) : ViewModel() {

    // Snapshot-состояние, а не StateFlow: поле ввода получает новое значение в том же кадре.
    var state: LoginState by mutableStateOf(if (sessionExpired) LoginState.Form() else LoginState.Restoring)
        private set

    init {
        // После завершённой сессии вход не пропускается, даже если код в хранилище ещё уцелел.
        if (!sessionExpired) viewModelScope.launch { state = restoredState() }
    }

    fun onCodeChange(code: String) {
        val form = state as? LoginState.Form ?: return
        state = form.copy(code = code, error = null)
    }

    fun submit() {
        val form = state as? LoginState.Form ?: return
        if (!form.canSubmit) return
        state = form.copy(inProgress = true, error = null)
        viewModelScope.launch { finish(signIn(form.code)) }
    }

    private suspend fun restoredState(): LoginState {
        val saved = storage(null) { session.current() }
        return if (saved != null && isEmployeeCode(saved)) LoginState.LoggedIn else LoginState.Form()
    }

    private suspend fun signIn(code: String): LoginError? =
        when (api.auth(code)) {
            is ApiResult.Success -> if (storage(false) { session.save(code); true }) null else LoginError.OTHER
            ApiResult.Unauthorized -> LoginError.UNKNOWN_CODE
            ApiResult.Network, is ApiResult.Failure -> LoginError.NO_CONNECTION
            else -> LoginError.OTHER
        }

    private fun finish(error: LoginError?) {
        val form = state as? LoginState.Form ?: return
        state = if (error == null) LoginState.LoggedIn else form.copy(inProgress = false, error = error)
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
