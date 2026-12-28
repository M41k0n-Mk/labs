package com.labs.stampede; // Pacote do Lab 02 isolando regras de proteção contra cache stampede.

import java.text.Normalizer; // Padroniza equivalentes Unicode antes de validar ou gerar chaves de cache.
import java.util.regex.Pattern; // Compila regex uma única vez para validar o formato estrito do identificador.

public final class CatalogInputGuard { // Classe utilitária final: impede herança e quebra de invariantes (LSP).

    private static final Pattern SAFE_KEY = Pattern.compile("^[a-zA-Z0-9_-]{3,64}$"); // Evita cache penetration e chaves arbitrárias.

    private CatalogInputGuard() {} // Bloqueia instanciação; não há estado de instância.

    public static String sanitizeProductId(String rawId) { // Pré-condição: rawId pode vir sujo da borda HTTP; pós-condição: chave normalizada e segura.
        if (rawId == null) { // Falha cedo (fail-fast) evita NullPointerException tardio em camadas internas.
            throw new CatalogExceptions.InvalidProductKeyException("Product id must not be null"); // Exceção de domínio sem vazar detalhes.
        }
        String normalized = Normalizer.normalize(rawId.trim(), Normalizer.Form.NFC); // Remove espaços e unifica acentos/Unicode.
        String withoutControlChars = normalized.replaceAll("[\\p{Cntrl}\\r\\n]", ""); // Mitiga log injection e quebra de framing em logs/headers.
        if (!SAFE_KEY.matcher(withoutControlChars).matches()) { // Bloqueia payloads malformados ou caracteres fora do alfabeto permitido.
            throw new CatalogExceptions.InvalidProductKeyException("Invalid product id format"); // Rejeita antes de consultar Redis ou PostgreSQL.
        }
        return withoutControlChars; // Retorna chave canônica pronta para compor a chave de cache.
    }
}
