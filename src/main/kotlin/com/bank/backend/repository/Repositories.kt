package com.bank.backend.repository

import com.bank.backend.model.*
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface AccountRepository : JpaRepository<Account, String> {
    fun findByCpf(cpf: String): Account?

    // PESSIMISTIC_WRITE executa "SELECT ... FOR UPDATE" no PostgreSQL:
    // trava a linha da conta até o fim da transação para impedir gasto duplo simultâneo
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.accountNumber = :accountNumber")
    fun findByAccountNumberForUpdate(accountNumber: String): Account?
}

interface IdempotencyRepository : JpaRepository<IdempotencyRecord, UUID>

interface TransferRepository : JpaRepository<Transfer, UUID> {
    fun findBySourceAccountOrDestinationAccountOrderByCreatedAtDesc(
        sourceAccount: String,
        destinationAccount: String,
        pageable: Pageable
    ): List<Transfer>
}
