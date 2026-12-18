package com.bank.backend.service

import com.bank.backend.model.*
import com.bank.backend.repository.AccountRepository
import com.bank.backend.repository.IdempotencyRepository
import com.bank.backend.repository.TransferRepository
import com.bank.backend.security.JwtService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.*

@Service
class BankService(
    private val accountRepo: AccountRepository,
    private val idempotencyRepo: IdempotencyRepository,
    private val transferRepo: TransferRepository,
    private val jwtService: JwtService
) {

    fun authenticate(cpf: String, password: String): TokenResponse? {
        val account = accountRepo.findByCpf(cpf) ?: return null
        if (account.passwordHash != password) return null

        return TokenResponse(
            access_token = jwtService.generateAccessToken(account.accountNumber),
            refresh_token = jwtService.generateRefreshToken(account.accountNumber),
            account_number = account.accountNumber,
            owner_name = account.ownerName
        )
    }

    fun getBalance(accountNumber: String): AccountBalanceResponse? {
        val account = accountRepo.findById(accountNumber).orElse(null) ?: return null
        return AccountBalanceResponse(
            account_number = account.accountNumber,
            owner_name = account.ownerName,
            balance = account.balance.toPlainString()
        )
    }

    fun getTransferStatus(idempotencyKey: UUID): TransferResponse? {
        val record = idempotencyRepo.findById(idempotencyKey).orElse(null) ?: return null
        return TransferResponse(
            idempotency_key = record.idempotencyKey.toString(),
            status = record.status,
            failure_reason = record.failureReason
        )
    }

    // @Transactional garante atomicidade ACID: ou salva tudo (débito + crédito + recibo) ou desfaz tudo
    @Transactional
    fun executeTransfer(
        idempotencyKey: UUID,
        sourceAccountNumber: String,
        destinationAccountNumber: String,
        amount: BigDecimal
    ): TransferResponse {
        // 1. Trava de Idempotência: se o UUID já existe, retorna o resultado salvo sem debitar de novo
        val existing = idempotencyRepo.findById(idempotencyKey).orElse(null)
        if (existing != null) {
            return TransferResponse(
                idempotency_key = existing.idempotencyKey.toString(),
                status = existing.status,
                failure_reason = existing.failureReason
            )
        }

        val record = IdempotencyRecord(
            idempotencyKey = idempotencyKey,
            accountNumber = sourceAccountNumber,
            status = "PROCESSING"
        )
        idempotencyRepo.saveAndFlush(record)

        if (sourceAccountNumber == destinationAccountNumber) {
            return failTransfer(record, sourceAccountNumber, destinationAccountNumber, amount, "Conta destino igual à origem.")
        }

        // 2. Lock Pessimista no PostgreSQL (SELECT ... FOR UPDATE)
        val sourceAccount = accountRepo.findByAccountNumberForUpdate(sourceAccountNumber)
            ?: throw IllegalArgumentException("Conta origem inválida")

        if (sourceAccount.balance < amount) {
            return failTransfer(record, sourceAccountNumber, destinationAccountNumber, amount, "Saldo insuficiente.")
        }

        val destAccount = accountRepo.findById(destinationAccountNumber).orElse(null)
            ?: return failTransfer(record, sourceAccountNumber, destinationAccountNumber, amount, "Conta destino não encontrada.")


        // 3. Movimenta os saldos e força o salvamento imediato no PostgreSQL
        sourceAccount.balance = sourceAccount.balance.subtract(amount)
        sourceAccount.updatedAt = OffsetDateTime.now()
        accountRepo.saveAndFlush(sourceAccount)

        destAccount.balance = destAccount.balance.add(amount)
        destAccount.updatedAt = OffsetDateTime.now()
        accountRepo.saveAndFlush(destAccount)

        // 4. Força o UPDATE de 'PROCESSING' para 'COMPLETED' na tabela de idempotência
        record.status = "COMPLETED"
        idempotencyRepo.saveAndFlush(record)

        transferRepo.saveAndFlush(
            Transfer(
                idempotencyKey = idempotencyKey,
                sourceAccount = sourceAccountNumber,
                destinationAccount = destinationAccountNumber,
                amount = amount,
                status = "COMPLETED"
            )
        )

        return TransferResponse(idempotencyKey.toString(), "COMPLETED")
    }

    private fun failTransfer(
        record: IdempotencyRecord,
        source: String,
        dest: String,
        amount: BigDecimal,
        reason: String
    ): TransferResponse {
        record.status = "FAILED"
        record.failureReason = reason
        idempotencyRepo.saveAndFlush(record)

        transferRepo.saveAndFlush(
            Transfer(
                idempotencyKey = record.idempotencyKey,
                sourceAccount = source,
                destinationAccount = dest,
                amount = amount,
                status = "FAILED",
                failureReason = reason
            )
        )
        return TransferResponse(record.idempotencyKey.toString(), "FAILED", reason)
    }
}
