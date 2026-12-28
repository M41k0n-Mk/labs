package com.labs.catalog.infrastructure.adapter.out; // Adapter de saída: traduz CatalogCachePort para Redis + coalescing local.

import com.labs.catalog.domain.model.ProductCatalogItem;
import com.labs.catalog.domain.port.out.CatalogCachePort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.function.Supplier;

@Component // Registra o adapter no contexto Spring Boot sem vazar Redis para o domínio.
public class RedisCatalogCacheAdapter implements CatalogCachePort {

    private final StringRedisTemplate redisTemplate; // Cliente Redis do Spring Data.
    private final long ttlSeconds; // TTL base da entrada fresca.
    private final long jitterMaxSeconds; // Dispersão aleatória para evitar expiração simultânea.
    private final long staleWindowSeconds; // Janela extra para stale-while-revalidate.
    private final ConcurrentHashMap<String, CompletableFuture<ProductCatalogItem>> inFlight = new ConcurrentHashMap<>(); // Single-flight local por chave.

    public RedisCatalogCacheAdapter(
            StringRedisTemplate redisTemplate,
            @Value("${catalog.cache.ttl-seconds:60}") long ttlSeconds,
            @Value("${catalog.cache.jitter-max-seconds:15}") long jitterMaxSeconds,
            @Value("${catalog.cache.stale-window-seconds:30}") long staleWindowSeconds
    ) {
        this.redisTemplate = redisTemplate;
        this.ttlSeconds = ttlSeconds;
        this.jitterMaxSeconds = jitterMaxSeconds;
        this.staleWindowSeconds = staleWindowSeconds;
    }

    @Override
    public Optional<ProductCatalogItem> findFresh(String productId) {
        String raw = redisTemplate.opsForValue().get(freshKey(productId)); // Em produção, prefira JSON/Protobuf com schema versionado.
        return raw == null ? Optional.empty() : Optional.of(deserialize(productId, raw, false));
    }

    @Override
    public Optional<ProductCatalogItem> findStaleUsable(String productId) {
        String raw = redisTemplate.opsForValue().get(staleKey(productId)); // Chave auxiliar de contingência para absorver picos.
        return raw == null ? Optional.empty() : Optional.of(deserialize(productId, raw, true));
    }

    @Override
    public ProductCatalogItem getOrLoadSingleFlight(String productId, Supplier<ProductCatalogItem> loader) {
        CompletableFuture<ProductCatalogItem> future = new CompletableFuture<>();
        CompletableFuture<ProductCatalogItem> existing = inFlight.putIfAbsent(productId, future); // Garante apenas 1 carga por chave nesta JVM.
        if (existing != null) {
            return existing.join(); // Coalesceia leituras concorrentes na mesma recarga.
        }
        try {
            ProductCatalogItem loaded = loader.get(); // Executa fonte primária (PostgreSQL).
            long jitter = jitterMaxSeconds > 0 ? ThreadLocalRandom.current().nextLong(0, jitterMaxSeconds + 1) : 0L;
            Duration freshTtl = Duration.ofSeconds(ttlSeconds + jitter); // TTL + jitter espalha futuras expirações.
            Duration staleTtl = freshTtl.plusSeconds(staleWindowSeconds);
            String encoded = loaded.title() + "|" + loaded.priceCents();
            redisTemplate.opsForValue().set(freshKey(productId), encoded, freshTtl); // Grava entrada fresca.
            redisTemplate.opsForValue().set(staleKey(productId), encoded, staleTtl); // Grava cópia para stale-while-revalidate.
            future.complete(loaded);
            return loaded;
        } catch (RuntimeException ex) {
            future.completeExceptionally(ex); // Libera threads aguardando em vez de travar o pool.
            throw ex;
        } finally {
            inFlight.remove(productId, future); // Remove apenas este future para não apagar recarga concorrente.
        }
    }

    private String freshKey(String id) { return "catalog:fresh:" + id; }
    private String staleKey(String id) { return "catalog:stale:" + id; }

    private ProductCatalogItem deserialize(String id, String raw, boolean stale) {
        // Em regex do Java, "\|" representa o caractere literal '|'; usar "\\|" no Python garante o escape correto no .java.
        String[] parts = raw.split("\\|", 2);
        return new ProductCatalogItem(id, parts[0], Long.parseLong(parts[1]), stale);
    }
}
