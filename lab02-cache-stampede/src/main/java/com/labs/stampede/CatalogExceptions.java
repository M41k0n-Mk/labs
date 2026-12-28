package com.labs.stampede; // Hierarquia de exceções explícitas para separar erros de entrada de falhas de contenção.

public final class CatalogExceptions { // Contêiner de exceções de domínio do catálogo.

    private CatalogExceptions() {} // Evita instanciação acidental.

    public static sealed class CatalogDomainException extends RuntimeException permits InvalidProductKeyException, StampedeTimeoutException { // Sealed restringe ramificações válidas.
        private final String errorCode; // Código estável para correlação em métricas e logs.

        protected CatalogDomainException(String errorCode, String message) { // Construtor protegido: só subclasses do domínio criam instâncias.
            super(message); // Preserva mensagem segura (sem segredos ou stack interno).
            this.errorCode = errorCode; // Registra código de erro do domínio.
        }

        public String getErrorCode() { // Expõe código sem mutabilidade.
            return errorCode; // Retorna identificador semântico.
        }
    }

    public static final class InvalidProductKeyException extends CatalogDomainException { // Erro de contrato na borda (mapeia para HTTP 400).
        public InvalidProductKeyException(String message) {
            super("INVALID_PRODUCT_KEY", message); // Padroniza código de validação.
        }
    }

    public static final class StampedeTimeoutException extends CatalogDomainException { // Falha ao aguardar recarga single-flight (mapeia para HTTP 503).
        public StampedeTimeoutException(String message) {
            super("CACHE_RELOAD_TIMEOUT", message); // Sinaliza saturação temporária na recarga do cache.
        }
    }
}
