package cz.feicargo.station.entity

import kotlin.uuid.Uuid

/** Názvy stanic podle ID; u neznámé stanice vrací její ID jako text. */
class StationNames(
    private val namesById: Map<Uuid, String>,
) {
    operator fun get(id: Uuid): String = namesById[id] ?: id.toString()
}
