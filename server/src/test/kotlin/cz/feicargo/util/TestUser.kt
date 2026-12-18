package cz.feicargo.util

import cz.feicargo.application.ROLE_ADMIN
import cz.feicargo.application.ROLE_CUSTOMER

/** Uživatelé, které do databáze vkládá migrace `insert_keycloak_users` (kromě [NEW_CUSTOMER]). */
enum class TestUser(
    val id: String,
    val username: String,
    val role: String,
) {
    ADMIN("a1b05d0e-0000-4000-8000-000000000001", "albus.dumbledore", ROLE_ADMIN),
    CUSTOMER("a1b05d0e-0000-4000-8000-000000000002", "harry.potter", ROLE_CUSTOMER),
    OTHER_CUSTOMER("a1b05d0e-0000-4000-8000-000000000003", "ron.weasley", ROLE_CUSTOMER),

    /** Registrovaný v Keycloaku, v databázi zatím není. */
    NEW_CUSTOMER("a1b05d0e-0000-4000-8000-000000000004", "neville.longbottom", ROLE_CUSTOMER),
    ;

    val email = "$username@example.com"
}
