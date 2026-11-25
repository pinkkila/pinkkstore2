package com.pinkkila.api.wallet;

import com.pinkkila.api.shared.web.ProblemType;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * The wallet's errors as Problem Details (ADR 0011). The exceptions themselves don't know about HTTP, so other
 * modules can call {@link WalletService} and handle them in Java. This handler applies to every controller, e.g. to
 * an order endpoint whose debit fails.
 */
@RestControllerAdvice
class WalletProblemHandler {

    static final ProblemType INSUFFICIENT_COINS =
            new ProblemType("insufficient-coins", "Insufficient coins", HttpStatus.UNPROCESSABLE_CONTENT);

    // 422, as the IETF Idempotency-Key header draft recommends for a key reused with a different payload
    static final ProblemType IDEMPOTENCY_KEY_REUSED =
            new ProblemType("idempotency-key-reused", "Idempotency key reused", HttpStatus.UNPROCESSABLE_CONTENT);

    /**
     * Extension members {@code balance} (the coins in the wallet) and {@code required} (the coins the debit needed).
     */
    @ExceptionHandler(InsufficientCoinsException.class)
    ProblemDetail handleInsufficientCoins(InsufficientCoinsException exception) {
        ProblemDetail problem = INSUFFICIENT_COINS.reject(exception.getMessage());
        problem.setProperty("balance", exception.getBalance());
        problem.setProperty("required", exception.getRequired());
        return problem;
    }

    @ExceptionHandler(IdempotencyKeyReusedException.class)
    ProblemDetail handleIdempotencyKeyReused(IdempotencyKeyReusedException exception) {
        return IDEMPOTENCY_KEY_REUSED.reject(exception.getMessage());
    }

}
