package com.labs.outbox; // Hierarquia selada de exceções de domínio para outbox e concorrência.

public final class OutboxExceptions { // Contêiner de exceções do domínio.

    private OutboxExceptions() {} // Evita instanciação acidental.

    public static sealed class OutboxDomainException extends RuntimeException permits InvalidAggregateException, VersionConflictException { // Restringe tipos válidos.
        private final String errorCode; // Código semântico para métricas e logs.

        protected OutboxDomainException(String errorCode, String message) { // Construtor protegido: apenas subclasses criam instâncias.
            super(message); // Mensagem segura sem detalhes internos.
            this.errorCode = errorCode; // Armazena código.
        }

        public String getErrorCode() { // Expõe código imutável.
            return errorCode; // Retorna identificador de erro.
        }
    }

    public static final class InvalidAggregateException extends OutboxDomainException { // Mapeia para HTTP 400.
        public InvalidAggregateException(String message) {
            super("INVALID_AGGREGATE", message); // Código de erro de validação.
        }
    }

    public static final class VersionConflictException extends OutboxDomainException { // Mapeia para HTTP 409 (optimistic locking).
        public VersionConflictException(String message) {
            super("OPTIMISTIC_LOCK_CONFLICT", message); // Sinaliza colisão de escrita concorrente.
        }
    }
}
