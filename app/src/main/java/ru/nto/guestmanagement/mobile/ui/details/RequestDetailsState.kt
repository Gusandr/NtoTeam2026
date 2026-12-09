package ru.nto.guestmanagement.mobile.ui.details

import ru.nto.guestmanagement.mobile.data.RequestDetails
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.formatDateTime

internal data class DetailsView(
    val id: String,
    val name: String,
    val phone: String,
    val organization: String?,
    val purpose: String,
    val validFrom: String,
    val validTo: String,
    val status: RequestStatus,
    val comment: String?,
    val createdAt: String,
    val updatedAt: String,
)

// «Ошибка первой загрузки» и «Нет связи» — разные ветви: одновременно они существовать не могут.
internal sealed interface DetailsContent {
    data object Loading : DetailsContent

    data object Failed : DetailsContent

    data class Loaded(val details: DetailsView, val offline: Boolean) : DetailsContent
}

internal enum class CancelError { ALREADY_REVIEWED, NO_CONNECTION, OTHER }

internal data class DetailsState(
    val content: DetailsContent = DetailsContent.Loading,
    val confirming: Boolean = false,
    val cancelling: Boolean = false,
    val cancelError: CancelError? = null,
    val sessionExpired: Boolean = false,
) {
    val canCancel: Boolean
        get() = content is DetailsContent.Loaded && content.details.status == RequestStatus.PENDING
}

internal fun RequestDetails.toView(): DetailsView = DetailsView(
    id = id.toString(),
    name = fullName,
    phone = phone,
    organization = organization?.takeIf { it.isNotBlank() },
    purpose = purpose,
    validFrom = dateTimeText(validFrom),
    validTo = dateTimeText(validTo),
    status = status,
    comment = comment?.takeIf { status == RequestStatus.REJECTED && it.isNotBlank() },
    createdAt = dateTimeText(createdAt),
    updatedAt = dateTimeText(updatedAt),
)

// Форматтер заготовки бросает исключение на дате вне контракта: тогда значение показывается как пришло.
private fun dateTimeText(apiValue: String): String =
    try {
        formatDateTime(apiValue)
    } catch (e: RuntimeException) {
        apiValue
    }
