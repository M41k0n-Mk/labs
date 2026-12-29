package com.labs.outbox; // Tradução centralizada de exceções para RFC 9457 ProblemDetail.

import org.springframework.http.HttpStatus; // Status HTTP semânticos.
import org.springframework.http.ProblemDetail; // Contrato padrão do Spring 6 / Boot 3.
import org.springframework.web.bind.annotation.ExceptionHandler; // Intercepta exceções na borda.
import org.springframework.web.bind.annotation.RestControllerAdvice; // Centraliza tratamento de erro.

@RestControllerAdvice // Evita try/catch duplicado nos controllers.
public class OutboxExceptionHandler { // Handler de borda HTTP.

    @ExceptionHandler(OutboxExceptions.InvalidAggregateException.class) // Entrada inválida -> 400 Bad Request.
    public ProblemDetail handleInvalid(OutboxExceptions.InvalidAggregateException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage()); // Monta ProblemDetail.
        problem.setProperty("code", ex.getErrorCode()); // Facilita correlação no cliente.
        return problem; // Sem stack trace.
    }

    @ExceptionHandler(OutboxExceptions.VersionConflictException.class) // Conflito de versão -> 409 Conflict.
    public ProblemDetail handleConflict(OutboxExceptions.VersionConflictException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage()); // Sinaliza necessidade de re leitura/retry com jitter.
        problem.setProperty("code", ex.getErrorCode()); // Código de concorrência.
        return problem; // Resposta limpa.
    }
}
