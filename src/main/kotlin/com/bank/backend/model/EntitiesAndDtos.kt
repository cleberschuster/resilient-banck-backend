package com.bank.backend.model

import jakarta.persistence.*
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

// --- ENTIDADES JPA (Espelham as tabelas do PostgreSQL) ---

@Entity
@Table(name = "accounts")
class Account(
    @Id
    @Column(name = "account_number")
    val accountNumber: String,

    @Column(unique = true, nullable = false)
    val cpf: String,

    @Column(name = "password_hash", nullable = false)
    val passwordHash: String,

    @Column(name = "owner_name", nullable = false)
    val ownerName: String,

    // BigDecimal evita qualquer erro de arredondamento financeiro
    @Column(nullable = false, precision = 19, scale = 4)
    var balance: BigDecimal,

    @Column(name = "updated_at")
    var updatedAt: OffsetDateTime = OffsetDateTime.now()
)

@Entity
@Table(name = "idempotency_records")
class IdempotencyRecord(
    @Id
    @Column(name = "idempotency_key")
    val idempotencyKey: UUID,

    @Column(name = "account_number", nullable = false)
    val accountNumber: String,

    @Column(nullable = false)
    var status: String,

    @Column(name = "failure_reason")
    var failureReason: String? = null,

    @Column(name = "created_at")
    val createdAt: OffsetDateTime = OffsetDateTime.now()
)

@Entity
@Table(name = "transfers")
class Transfer(
    @Id
    val id: UUID = UUID.randomUUID(),

    @Column(name = "idempotency_key", unique = true, nullable = false)
    val idempotencyKey: UUID,

    @Column(name = "source_account", nullable = false)
    val sourceAccount: String,

    @Column(name = "destination_account", nullable = false)
    val destinationAccount: String,

    @Column(nullable = false, precision = 19, scale = 4)
    val amount: BigDecimal,

    @Column(nullable = false)
    val status: String,

    @Column(name = "failure_reason")
    val failureReason: String? = null,

    @Column(name = "created_at")
    val createdAt: OffsetDateTime = OffsetDateTime.now()
)

// --- DTOs (JSON exato esperado pelo App Android) ---

data class LoginRequest(val cpf: String, val password: String)
data class RefreshRequest(val refresh_token: String)

data class TokenResponse(
    val access_token: String,
    val refresh_token: String,
    val account_number: String,
    val owner_name: String
)

data class TransferRequest(
    val destination_account: String,
    val amount: String
)

data class TransferResponse(
    val idempotency_key: String,
    val status: String,
    val failure_reason: String? = null
)

data class AccountBalanceResponse(
    val account_number: String,
    val owner_name: String,
    val balance: String
)
