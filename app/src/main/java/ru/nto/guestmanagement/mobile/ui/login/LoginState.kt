package ru.nto.guestmanagement.mobile.ui.login

internal enum class LoginError { UNKNOWN_CODE, NO_CONNECTION, OTHER }

internal sealed interface LoginState {
    // Сохранённый код ещё читается: экран пуст, чтобы форма не мелькала при пропуске входа.
    data object Restoring : LoginState

    data class Form(
        val code: String = "",
        val inProgress: Boolean = false,
        val error: LoginError? = null,
    ) : LoginState {
        val canSubmit: Boolean get() = !inProgress && isEmployeeCode(code)
    }

    data object LoggedIn : LoginState
}

private val EMPLOYEE_CODE = Regex("[A-Za-z0-9]{4}")

internal fun isEmployeeCode(value: String): Boolean = EMPLOYEE_CODE.matches(value)
