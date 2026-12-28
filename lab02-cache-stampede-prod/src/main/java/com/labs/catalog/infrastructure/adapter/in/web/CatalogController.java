package com.labs.catalog.infrastructure.adapter.in.web; // Adapter de entrada HTTP REST.

import com.labs.catalog.application.GetProductCatalogUseCase;
import com.labs.catalog.domain.model.ProductCatalogItem;
import com.labs.catalog.domain.port.out.CatalogCachePort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/catalog") // Versionamento explícito para compatibilidade de contratos.
public class CatalogController {

    private final GetProductCatalogUseCase useCase;

    public CatalogController(GetProductCatalogUseCase useCase) {
        this.useCase = useCase;
    }

    @Configuration
    static class UseCaseConfig {
        @Bean // Wiring explícito mantém o domínio livre de anotações do Spring.
        GetProductCatalogUseCase getProductCatalogUseCase(CatalogCachePort cachePort) {
            return new GetProductCatalogUseCase(cachePort);
        }
    }

    @GetMapping("/products/{productId}")
    public ResponseEntity<ProductCatalogItem> getProduct(@PathVariable String productId) {
        ProductCatalogItem item = useCase.execute(productId);
        return ResponseEntity.ok()
                .header("X-Cache-Stale", String.valueOf(item.stale())) // Expõe sinal de degradação para observabilidade/CDN.
                .body(item);
    }
}
