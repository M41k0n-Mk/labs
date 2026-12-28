package com.labs.catalog.domain.model; // Camada de domínio pura: sem anotações de Spring, JPA ou Jackson.

import java.text.Normalizer; // Normaliza Unicode para evitar chaves duplicadas visualmente idênticas.
import java.util.Objects; // Garante invariantes explícitas na criação do Value Object/entidade.
import java.util.regex.Pattern; // Validação estrita do identificador de produto.

public record ProductCatalogItem(String productId, String title, long priceCents, boolean stale) { // Record imutável expressa estado sem mutação acidental.

    private static final Pattern SAFE_ID = Pattern.compile("^[a-zA-Z0-9_-]{3,64}$"); // Bloqueia caracteres de controle e log injection.

    public ProductCatalogItem { // Construtor compacto valida invariantes na construção.
        Objects.requireNonNull(productId, "productId must not be null");
        String normalized = Normalizer.normalize(productId.trim(), Normalizer.Form.NFC)
                .replaceAll("[\\p{Cntrl}\\r\\n]", ""); // Remove quebras de linha que forjariam logs.
        if (!SAFE_ID.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid productId format"); // Falha cedo antes de tocar Redis ou banco.
        }
        productId = normalized;
        if (priceCents < 0) {
            throw new IllegalArgumentException("priceCents must be non-negative"); // Invariante financeira de domínio.
        }
    }
}
