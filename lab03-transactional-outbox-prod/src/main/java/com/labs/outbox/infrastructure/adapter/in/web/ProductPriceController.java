package com.labs.outbox.infrastructure.adapter.in.web; // Adapter HTTP REST para atualização de preço com controle de versão.

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.labs.outbox.application.UpdateProductPriceUseCase;
import com.labs.outbox.domain.port.out.OutboxStorePort;

@RestController
@RequestMapping("/api/v1/products")
public class ProductPriceController {

    private final UpdateProductPriceUseCase useCase;

    public ProductPriceController(UpdateProductPriceUseCase useCase) {
        this.useCase = useCase;
    }

    @Configuration
    static class UseCaseConfig {
        @Bean // Wiring explícito preserva o domínio livre de anotações de framework.
        UpdateProductPriceUseCase updateProductPriceUseCase(OutboxStorePort outboxStorePort) {
            return new UpdateProductPriceUseCase(outboxStorePort);
        }
    }

    public record PriceRequest(long expectedVersion, long newPriceCents) {}

    @PutMapping("/{productId}/price")
    public ResponseEntity<UpdateProductPriceUseCase.Result> updatePrice(
            @PathVariable String productId,
            @RequestBody PriceRequest request
    ) {
        UpdateProductPriceUseCase.Result result = useCase.execute(productId, request.expectedVersion(), request.newPriceCents());
        return ResponseEntity.accepted().body(result); // 202 Accepted: commit feito no DB/Outbox; propagação ao cache/SQS é assíncrona.
    }
}
