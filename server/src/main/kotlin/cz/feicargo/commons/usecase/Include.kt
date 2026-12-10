package cz.feicargo.commons.usecase

/**
 * Související data, která si klient může nechat k odpovědi přidat (hlavička `X-Include`).
 */
enum class Include(
    val key: String,
) {
    TRAIN_SET("trainSet"),
    CARGO_TYPE("cargoType"),
    STATION("station"),
    WAGON("wagon"),
    USER("user"),
    RAILWAY_NODE("railwayNode"),
    LOCOMOTIVE("locomotive"),
    ;

    companion object {
        fun fromKey(key: String): Include? = entries.firstOrNull { it.key == key }
    }
}

/** Načte data jen tehdy, pokud klient o [include] požádal; jinak vrátí `null`. */
suspend fun <T> Set<Include>.loadIf(
    include: Include,
    load: suspend () -> List<T>,
): List<T>? = if (include in this) load() else null
