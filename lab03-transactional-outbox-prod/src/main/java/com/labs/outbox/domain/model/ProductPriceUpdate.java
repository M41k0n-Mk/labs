package com.labs.outbox.domain.model; // Domínio puro: sem anotações de Spring, JPA ou Jackson.

import java.text.Normalizer; // Padroniza Unicode para evitar chaves duplicadas ou anomalias de texto.
import java.util.Objects; // Garante invariantes explícitas.
import java.util.regex.Pattern; // Validação estrita do identificador do agregado.

public record ProductPriceUpdate(String productId, long expectedVersion, long newPriceCents) { // Record imutável expressa intenção de escrita.

    private static final Pattern SAFE_ID = Pattern.compile("^[a-zA-Z0-9_-]{3,64}$"); // Bloqueia caracteres de controle e log injection.

    public ProductPriceUpdate { // Construtor compacto valida pré-condições na borda do domínio.
        Objects.requireNonNull(productId, "productId must not be null");
        String sanitized = Normalizer.normalize(productId.trim(), Normalizer.Form.NFC)
                .replaceAll("[\\p{Cntrl}\\r\\n]", ""); // Mitiga log injection e quebra de framing.
        if (!SAFE_ID.matcher(sanitized).matches()) {
            throw new IllegalArgumentException("Invalid productId format"); // Falha cedo antes de abrir transação.
        }
        if (expectedVersion < 0) {
            throw new IllegalArgumentException("expectedVersion must be non-negative"); // Evita versão inválida.
        }
        if (newPriceCents < 0) {
            throw new IllegalArgumentException("newPriceCents must be non-negative"); // Invariante financeira.
        }
        productId = sanitized;
    }
}
