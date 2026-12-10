package cz.feicargo.util

import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.v1.r2dbc.R2dbcTransaction
import org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction

abstract class ExposedRepositoryTest {
    protected fun repositoryTest(block: suspend R2dbcTransaction.() -> Unit) =
        runBlocking {
            suspendTransaction(TestDatabase.database) {
                maxAttempts = 1
                block()
                connection().rollback()
            }
        }
}
