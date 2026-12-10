package com.bank.backend.security

import io.jsonwebtoken.Claims
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.springframework.stereotype.Service
import java.nio.charset.StandardCharsets
import java.util.Date

@Service
class JwtService {
    // Chave secreta com no mínimo 256 bits (32+ caracteres) exigida pelo algoritmo HMAC-SHA256
    private val secretKey = Keys.hmacShaKeyFor(
        "chave_secreta_bancaria_256_bits_nao_expor_12345".toByteArray(StandardCharsets.UTF_8)
    )

    // Access Token válido por 15 minutos
    fun generateAccessToken(accountNumber: String): String = Jwts.builder()
        .subject(accountNumber)
        .claim("type", "access")
        .issuedAt(Date())
        .expiration(Date(System.currentTimeMillis() + 15 * 60 * 1000L))
        .signWith(secretKey)
        .compact()

    // Refresh Token válido por 7 dias (permite o WorkManager do Android renovar a sessão offline)
    fun generateRefreshToken(accountNumber: String): String = Jwts.builder()
        .subject(accountNumber)
        .claim("type", "refresh")
        .issuedAt(Date())
        .expiration(Date(System.currentTimeMillis() + 7 * 24 * 60 * 60 * 1000L))
        .signWith(secretKey)
        .compact()

    // Valida a assinatura e a expiração do token recebido
    fun parseClaims(token: String): Claims? = try {
        Jwts.parser().verifyWith(secretKey).build().parseSignedClaims(token).payload
    } catch (e: Exception) {
        null
    }
}
