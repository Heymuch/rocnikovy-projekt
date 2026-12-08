package cz.feicargo.commons.page

/** Jedna stránka výsledků spolu s celkovým počtem záznamů. */
data class Page<T>(
    val items: List<T>,
    val request: PageRequest,
    val totalCount: Long,
) {
    val totalPages: Int
        get() = ((totalCount + request.size - 1) / request.size).toInt()

    fun <R> map(transform: (T) -> R): Page<R> =
        Page(items.map(transform), request, totalCount)
}
