package ru.nto.guestmanagement.mobile.ui.list

import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestSummary
import ru.nto.guestmanagement.mobile.data.formatDate
import ru.nto.guestmanagement.mobile.data.formatInterval

internal enum class ListFilter(val status: RequestStatus?) {
    ALL(null),
    PENDING(RequestStatus.PENDING),
    APPROVED(RequestStatus.APPROVED),
    REJECTED(RequestStatus.REJECTED),
    CANCELLED(RequestStatus.CANCELLED),
}

internal data class RequestCard(
    val id: Long,
    val name: String,
    val date: String,
    val time: String,
    val status: RequestStatus,
)

// «Ошибка первой загрузки» и «Нет связи» — разные ветви: одновременно они существовать не могут.
internal sealed interface ListContent {
    data object Loading : ListContent

    data object Failed : ListContent

    data class Loaded(val cards: List<RequestCard>, val offline: Boolean) : ListContent
}

internal enum class ListExit { LOGGED_OUT, SESSION_EXPIRED }

internal data class ListState(
    val filter: ListFilter = ListFilter.ALL,
    val content: ListContent = ListContent.Loading,
    val exit: ListExit? = null,
)

internal fun RequestSummary.toCard(): RequestCard = RequestCard(id, fullName, dateText(), timeText(), status)

// Форматтеры заготовки бросают исключение на дате вне контракта: тогда значение показывается как пришло.
private fun RequestSummary.dateText(): String =
    try {
        formatDate(validFrom)
    } catch (e: RuntimeException) {
        validFrom
    }

private fun RequestSummary.timeText(): String =
    try {
        formatInterval(validFrom, validTo)
    } catch (e: RuntimeException) {
        validFrom + "–" + validTo
    }
