package cz.feicargo.util

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import java.util.Base64
import kotlin.io.path.createTempFile
import kotlin.io.path.writeText

/**
 * Náhrada Keycloaku pro testy: vydává access tokeny se stejnými claimy a stejným podpisem (RS256).
 * Server je ověřuje beze změny, jen si veřejný klíč načte ze souboru na adrese [jwksUrl].
 */
object TestTokenIssuer {
    const val ISSUER = "http://keycloak.test/realms/feicargo"
    const val AUDIENCE = "feicargo-server"

    private const val KEY_ID = "test-key"

    private val keyPair =
        KeyPairGenerator
            .getInstance("RSA")
            .apply { initialize(2048) }
            .generateKeyPair()

    private val publicKey = keyPair.public as RSAPublicKey

    private val algorithm = Algorithm.RSA256(publicKey, keyPair.private as RSAPrivateKey)

    val jwksUrl: String by lazy {
        val file = createTempFile("jwks", ".json")
        file.toFile().deleteOnExit()
        file.writeText(
            """
            {
                "keys": [{
                    "kid": "$KEY_ID",
                    "kty": "RSA",
                    "alg": "RS256",
                    "use": "sig",
                    "n": "${publicKey.modulus.toBase64Url()}",
                    "e": "${publicKey.publicExponent.toBase64Url()}"
                }]
            }
            """.trimIndent(),
        )
        file.toUri().toString()
    }

    fun issueToken(user: TestUser): String =
        JWT
            .create()
            .withKeyId(KEY_ID)
            .withIssuer(ISSUER)
            .withAudience(AUDIENCE)
            .withSubject(user.id)
            .withClaim("email", user.email)
            .withClaim("preferred_username", user.username)
            .withClaim("roles", listOf(user.role))
            .withExpiresAt(Instant.now().plusSeconds(300))
            .sign(algorithm)

    private fun BigInteger.toBase64Url(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(toByteArray())
}
