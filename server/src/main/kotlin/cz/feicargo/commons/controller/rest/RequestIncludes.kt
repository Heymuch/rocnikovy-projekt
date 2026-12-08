package cz.feicargo.commons.controller.rest

import cz.feicargo.commons.usecase.Include
import io.ktor.server.application.ApplicationCall

const val INCLUDE_HEADER = "X-Include"

/** Načte seznam požadovaných souvisejících dat z hlavičky `X-Include`; neznámé hodnoty ignoruje. */
fun ApplicationCall.requestedIncludes(): Set<Include> =
    request.headers[INCLUDE_HEADER]
        .orEmpty()
        .split(",")
        .mapNotNull { Include.fromKey(it.trim()) }
        .toSet()
