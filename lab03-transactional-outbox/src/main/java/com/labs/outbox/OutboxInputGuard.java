package com.labs.outbox; // Pacote do Lab 03 isolando validações de borda e sanitização.

import java.text.Normalizer; // Padroniza equivalentes Unicode antes de validar chaves e gerar eventos.
import java.util.regex.Pattern; // Regex compilada para impedir chaves arbitrárias e injeção em logs.

public final class OutboxInputGuard { // Classe final: impede herança e quebra de invariantes (LSP).

    private static final Pattern SAFE_ID = Pattern.compile("^[a-zA-Z0-9_-]{3,64}$"); // Alfabeto estrito para agregados.

    private OutboxInputGuard() {} // Impede instanciação; utilitário sem estado.

    public static String sanitizeAggregateId(String rawId) { // Pré-condição: rawId externo; pós-condição: ID normalizado e seguro.
        if (rawId == null) { // Fail-fast evita NPE tardio em transações ou filas.
            throw new OutboxExceptions.InvalidAggregateException("Aggregate id must not be null"); // Erro de borda seguro.
        }
        String normalized = Normalizer.normalize(rawId.trim(), Normalizer.Form.NFC); // Remove espaços e unifica Unicode.
        String clean = normalized.replaceAll("[\\p{Cntrl}\\r\\n]", ""); // Remove caracteres de controle (anti-log injection).
        if (!SAFE_ID.matcher(clean).matches()) { // Rejeita caracteres fora do contrato.
            throw new OutboxExceptions.InvalidAggregateException("Invalid aggregate id format"); // Bloqueia antes de tocar DB/outbox.
        }
        return clean; // Retorna identificador canônico.
    }

    public static long validatePriceCents(long priceCents) { // Garante invariante financeira antes de abrir transação.
        if (priceCents < 0) { // Preço negativo viola regra de domínio.
            throw new OutboxExceptions.InvalidAggregateException("Price must be non-negative"); // Falha explícita.
        }
        return priceCents; // Valor válido.
    }
}
