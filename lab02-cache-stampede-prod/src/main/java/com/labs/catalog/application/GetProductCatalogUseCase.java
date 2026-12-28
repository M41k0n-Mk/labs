package com.labs.catalog.application; // Caso de uso: orquestra leitura, fallback stale e recarga sem acoplar a HTTP/Redis.

import com.labs.catalog.domain.model.ProductCatalogItem;
import com.labs.catalog.domain.port.out.CatalogCachePort;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class GetProductCatalogUseCase { // Classe de aplicação pura (sem @Service do Spring para facilitar testes isolados).

    private final CatalogCachePort cachePort; // Porta de cache injetada.
    private final ConcurrentHashMap<String, CompletableFuture<ProductCatalogItem>> backgroundRefreshes = new ConcurrentHashMap<>(); // Evita duplicar refresh assíncrono.

    public GetProductCatalogUseCase(CatalogCachePort cachePort) {
        this.cachePort = cachePort;
    }

    public ProductCatalogItem execute(String rawProductId) {
        ProductCatalogItem probe = new ProductCatalogItem(rawProductId, "probe", 0L, false); // Valida e normaliza ID antes de qualquer I/O.
        String productId = probe.productId();

        return cachePort.findFresh(productId) // 1. Caminho rápido: cache fresco.
                .orElseGet(() -> handleMissOrStale(productId)); // 2. Miss: avalia stale-while-revalidate ou single-flight.
    }

    private ProductCatalogItem handleMissOrStale(String productId) {
        var stale = cachePort.findStaleUsable(productId); // Verifica se há versão tolerável para absorver o pico.
        if (stale.isPresent()) {
            triggerBackgroundRefresh(productId); // Atualiza em background sem bloquear o usuário.
            return new ProductCatalogItem(stale.get().productId(), stale.get().title(), stale.get().priceCents(), true);
        }
        return cachePort.getOrLoadSingleFlight(productId, () -> loadFromPrimaryStore(productId)); // Sem stale: 1 única carga bloqueante.
    }

    private void triggerBackgroundRefresh(String productId) {
        CompletableFuture<ProductCatalogItem> task = new CompletableFuture<>();
        if (backgroundRefreshes.putIfAbsent(productId, task) != null) {
            return; // Já existe refresh em andamento para essa chave.
        }
        CompletableFuture.supplyAsync(() -> cachePort.getOrLoadSingleFlight(productId, () -> loadFromPrimaryStore(productId)))
                .whenComplete((res, err) -> {
                    backgroundRefreshes.remove(productId, task); // Limpa mapa para não vazar memória.
                    if (err != null) task.completeExceptionally(err);
                    else task.complete(res);
                });
    }

    private ProductCatalogItem loadFromPrimaryStore(String productId) {
        // Em produção, este adapter/repositório consulta PostgreSQL com HikariCP e timeouts configurados.
        return new ProductCatalogItem(productId, "Flash Sale Item " + productId, 19900L, false);
    }
}
