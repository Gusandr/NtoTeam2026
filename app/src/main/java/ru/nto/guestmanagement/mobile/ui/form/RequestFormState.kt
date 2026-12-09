package ru.nto.guestmanagement.mobile.ui.form

internal enum class FormField { FULL_NAME, PHONE, ORGANIZATION, PURPOSE, DATE, TIME_FROM, TIME_TO }

internal enum class FieldProblem {
    FULL_NAME_LENGTH,
    PHONE_FORMAT,
    ORGANIZATION_LENGTH,
    PURPOSE_LENGTH,
    DATE_INVALID,
    TIME_FROM_INVALID,
    TIME_FROM_PAST,
    TIME_TO_INVALID,
    TIME_TO_NOT_AFTER_START,
}

internal enum class CommonError { DUPLICATE, NO_CONNECTION, OTHER }

internal enum class FormExit { CREATED, SESSION_EXPIRED }

internal data class FormState(
    val values: Map<FormField, String> = emptyMap(),
    val attempted: Boolean = false,
    val problems: Map<FormField, FieldProblem> = emptyMap(),
    val serverErrors: Map<FormField, String> = emptyMap(),
    val commonError: CommonError? = null,
    val submitting: Boolean = false,
    val exit: FormExit? = null,
) {
    fun value(field: FormField): String = values[field].orEmpty()
}

// Ключи `errors` — имена полей тела запроса: у даты своего ключа нет, время начала и окончания приходят как validFrom и validTo.
private val SERVER_KEYS = mapOf(
    "fullName" to FormField.FULL_NAME,
    "phone" to FormField.PHONE,
    "organization" to FormField.ORGANIZATION,
    "purpose" to FormField.PURPOSE,
    "validFrom" to FormField.TIME_FROM,
    "validTo" to FormField.TIME_TO,
)

internal fun Map<String, String>.toFieldErrors(): Map<FormField, String> {
    val known = LinkedHashMap<FormField, String>()
    for ((key, text) in this) {
        val field = SERVER_KEYS[key]
        if (field != null) known[field] = text
    }
    return known
}
