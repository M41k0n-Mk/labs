package com.labs.stampede; // Tradução centralizada de exceções para RFC 9457 ProblemDetail.

import org.springframework.http.HttpStatus; // Status HTTP semânticos.
import org.springframework.http.ProblemDetail; // Padrão moderno do Spring 6 / Boot 3 para respostas de erro.
import org.springframework.web.bind.annotation.ExceptionHandler; // Intercepta exceções lançadas pelos controllers.
import org.springframework.web.bind.annotation.RestControllerAdvice; // Centraliza tratamento de erro fora da lógica de negócio.

@RestControllerAdvice // Evita try/catch espalhado e padroniza contratos de erro.
public class CatalogExceptionHandler { // Handler de borda HTTP.

    @ExceptionHandler(CatalogExceptions.InvalidProductKeyException.class) // Mapeia erro de entrada para 400 Bad Request.
    public ProblemDetail handleInvalidKey(CatalogExceptions.InvalidProductKeyException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage()); // Monta corpo RFC 9457.
        problem.setProperty("code", ex.getErrorCode()); // Inclui código de domínio para clientes e observabilidade.
        return problem; // Nunca expõe stack trace.
    }

    @ExceptionHandler(CatalogExceptions.StampedeTimeoutException.class) // Mapeia timeout de recarga para 503 Service Unavailable.
    public ProblemDetail handleStampedeTimeout(CatalogExceptions.StampedeTimeoutException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage()); // Sinaliza backpressure/sobrecarga.
        problem.setProperty("code", ex.getErrorCode()); // Facilita decisão de retry/jitter no caller.
        return problem; // Resposta limpa e previsível.
    }
}
