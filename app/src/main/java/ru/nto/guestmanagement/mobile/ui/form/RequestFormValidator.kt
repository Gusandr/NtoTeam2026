package ru.nto.guestmanagement.mobile.ui.form

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import ru.nto.guestmanagement.mobile.data.CreateRequestBody
import ru.nto.guestmanagement.mobile.data.toApi

internal sealed interface FormValidation {
    val problems: Map<FormField, FieldProblem>

    data class Valid(val body: CreateRequestBody) : FormValidation {
        override val problems: Map<FormField, FieldProblem> get() = emptyMap()
    }

    data class Invalid(override val problems: Map<FormField, FieldProblem>) : FormValidation
}

private val FULL_NAME_LENGTHS = 5..150
private val PURPOSE_LENGTHS = 5..200
private const val ORGANIZATION_MAX_LENGTH = 150

// Только цифры ASCII: `\d` на Android принимает цифры любой письменности.
private val PHONE = Regex("\\+7[0-9]{10}")
private val DATE = Regex("([0-9]{2})\\.([0-9]{2})\\.([0-9]{4})")
private val TIME = Regex("([0-9]{2}):([0-9]{2})")
private const val LAST_HOUR = 23
private const val LAST_MINUTE = 59

/**
 * Правила раздела 3.4 ТЗ. У всех значений сначала удаляются крайние пробелы; в запрос идут нормализованные значения.
 * [now] — текущее время в `Europe/Moscow`: начало ровно в этот момент допустимо.
 */
internal fun validateForm(values: Map<FormField, String>, now: LocalDateTime): FormValidation {
    fun text(field: FormField): String = values[field].orEmpty().trim()

    val fullName = text(FormField.FULL_NAME)
    val phone = text(FormField.PHONE)
    val organization = text(FormField.ORGANIZATION)
    val purpose = text(FormField.PURPOSE)
    val date = parseDate(text(FormField.DATE))
    val from = parseTime(text(FormField.TIME_FROM))
    val to = parseTime(text(FormField.TIME_TO))

    val problems = LinkedHashMap<FormField, FieldProblem>()
    if (fullName.length !in FULL_NAME_LENGTHS) problems[FormField.FULL_NAME] = FieldProblem.FULL_NAME_LENGTH
    if (!PHONE.matches(phone)) problems[FormField.PHONE] = FieldProblem.PHONE_FORMAT
    if (organization.length > ORGANIZATION_MAX_LENGTH) problems[FormField.ORGANIZATION] = FieldProblem.ORGANIZATION_LENGTH
    if (purpose.length !in PURPOSE_LENGTHS) problems[FormField.PURPOSE] = FieldProblem.PURPOSE_LENGTH
    if (date == null) problems[FormField.DATE] = FieldProblem.DATE_INVALID
    if (from == null) {
        problems[FormField.TIME_FROM] = FieldProblem.TIME_FROM_INVALID
    } else if (date != null && LocalDateTime.of(date, from) < now) {
        problems[FormField.TIME_FROM] = FieldProblem.TIME_FROM_PAST
    }
    // Окончание в тот же день, что и начало, по построению: дата у них общая.
    if (to == null) {
        problems[FormField.TIME_TO] = FieldProblem.TIME_TO_INVALID
    } else if (from != null && to <= from) {
        problems[FormField.TIME_TO] = FieldProblem.TIME_TO_NOT_AFTER_START
    }
    if (problems.isNotEmpty() || date == null || from == null || to == null) return FormValidation.Invalid(problems)

    return FormValidation.Valid(
        CreateRequestBody(
            fullName = fullName,
            phone = phone,
            organization = organization.ifEmpty { null },
            purpose = purpose,
            validFrom = LocalDateTime.of(date, from).toApi(),
            validTo = LocalDateTime.of(date, to).toApi(),
        ),
    )
}

private fun parseDate(text: String): LocalDate? {
    val (day, month, year) = DATE.matchEntire(text)?.destructured ?: return null
    return try {
        LocalDate.of(year.toInt(), month.toInt(), day.toInt())
    } catch (e: DateTimeException) {
        null
    }
}

private fun parseTime(text: String): LocalTime? {
    val (hour, minute) = TIME.matchEntire(text)?.destructured ?: return null
    if (hour.toInt() > LAST_HOUR || minute.toInt() > LAST_MINUTE) return null
    return LocalTime.of(hour.toInt(), minute.toInt())
}
