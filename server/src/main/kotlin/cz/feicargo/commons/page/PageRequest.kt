package cz.feicargo.commons.page

data class PageRequest(
    val page: Int = 0,
    val size: Int = DEFAULT_SIZE,
) {
    init {
        require(page >= 0) { "Page must be greater than or equal to 0." }
        require(size in 1..MAX_SIZE) { "Page size must be between 1 and $MAX_SIZE." }
    }

    companion object {
        const val DEFAULT_SIZE = 20
        const val MAX_SIZE = 100
    }
}
