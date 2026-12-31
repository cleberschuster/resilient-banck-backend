package com.bank.backend.controller

import com.bank.backend.model.*
import com.bank.backend.security.JwtService
import com.bank.backend.service.BankService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import java.math.BigDecimal
import java.util.UUID

@RestController
@RequestMapping("/v1")
class BankController(
    private val bankService: BankService,
    private val jwtService: JwtService
) {

    @PostMapping("/auth/login")
    fun login(@RequestBody req: LoginRequest): ResponseEntity<Any> {
        val tokens = bankService.authenticate(req.cpf, req.password)
            ?: return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("CPF ou senha inválidos.")
        return ResponseEntity.ok(tokens)
    }

    @PostMapping("/auth/refresh")
    fun refresh(@RequestBody req: RefreshRequest): ResponseEntity<Any> {
        val claims = jwtService.parseClaims(req.refresh_token)
        if (claims == null || claims["type"] != "refresh") {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Refresh token inválido.")
        }
        val account = claims.subject
        return ResponseEntity.ok(
            TokenResponse(
                access_token = jwtService.generateAccessToken(account),
                refresh_token = jwtService.generateRefreshToken(account),
                account_number = account,
                owner_name = ""
            )
        )
    }

    @GetMapping("/account/balance")
    fun getBalance(auth: Authentication): ResponseEntity<Any> {
        val balance = bankService.getBalance(auth.name)
            ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(balance)
    }

    @PostMapping("/transfers")
    fun createTransfer(
        auth: Authentication,
        @RequestHeader("Idempotency-Key") idempotencyKey: String,
        @RequestBody req: TransferRequest
    ): ResponseEntity<TransferResponse> {

//        println("⏳ [TESTE] Requisição recebida! Aguardando 15 segundos antes de processar...")
//
//        // Segura a thread por 15 segundos para dar tempo de você desligar a internet do emulador
//        Thread.sleep(15_000)
//
//        println("🚀 [TESTE] Processando transferência no banco de dados...")
        val result = bankService.executeTransfer(
            idempotencyKey = UUID.fromString(idempotencyKey),
            sourceAccountNumber = auth.name,
            destinationAccountNumber = req.destination_account,
            amount = BigDecimal(req.amount)
        )

//        println("✅ [TESTE] Transferência gravada no PostgreSQL! Enviando resposta...")
        return ResponseEntity.ok(result)
    }

    @GetMapping("/transfers/status/{idempotencyKey}")
    fun getTransferStatus(@PathVariable idempotencyKey: String): ResponseEntity<Any> {
        val status = bankService.getTransferStatus(UUID.fromString(idempotencyKey))
            ?: return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Transação não encontrada.")
        return ResponseEntity.ok(status)
    }

    @GetMapping("/transfers/history")
    fun getTransferHistory(
        auth: Authentication,
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "20") size: Int
    ): ResponseEntity<List<TransferResponse>> {
        val history = bankService.getTransferHistory(
            accountNumber = auth.name,
            page = page,
            size = size
        )
        return ResponseEntity.ok(history)
    }
}
