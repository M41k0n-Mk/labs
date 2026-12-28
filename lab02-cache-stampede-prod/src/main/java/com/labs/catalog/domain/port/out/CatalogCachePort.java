package com.labs.catalog.domain.port.out; // Porta de saída (Hexagonal): o domínio define o contrato, não o Redis.

import com.labs.catalog.domain.model.ProductCatalogItem;
import java.util.Optional;
import java.util.function.Supplier;

public interface CatalogCachePort { // Abstrai cache-aside + proteção anti-stampede.

    Optional<ProductCatalogItem> findFresh(String productId); // Retorna apenas se ainda estiver dentro do TTL válido.

    Optional<ProductCatalogItem> findStaleUsable(String productId); // Permite degradação controlada (stale-while-revalidate).

    ProductCatalogItem getOrLoadSingleFlight(String productId, Supplier<ProductCatalogItem> loader); // Coalesceia leituras concorrentes por chave.
}
