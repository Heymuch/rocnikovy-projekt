package cz.feicargo.util

import cz.feicargo.commons.persistence.TransactionManager

/**
 * Transakce bez databáze. Hlídá pravidla, na kterých závisí produkční kód: repozitáře se volají
 * jen uvnitř transakce a pomalé nebo vnější operace (e-maily, Keycloak, výpočet objednávky) mimo ni.
 */
class FakeTransactionManager : TransactionManager {
    private var depth = 0

    /** Je-li nastavena, vyhodí se místo potvrzení transakce. */
    var commitFailure: Exception? = null

    override suspend fun <T> newTransaction(body: suspend () -> T): T {
        depth++
        val result =
            try {
                body()
            } finally {
                depth--
            }
        // Vnořená transakce se potvrzuje až s vnější
        if (depth == 0) commitFailure?.let { throw it }
        return result
    }

    fun requireActive() = check(depth > 0) { "Repository was called outside of a transaction." }

    fun requireInactive() = check(depth == 0) { "Operation must not run inside of a transaction." }
}
