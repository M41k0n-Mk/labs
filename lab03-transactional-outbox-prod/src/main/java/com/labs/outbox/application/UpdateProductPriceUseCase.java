package com.labs.outbox.application; // Caso de uso: orquestra a atualização atômica com Outbox.

import com.labs.outbox.domain.model.ProductPriceUpdate;
import com.labs.outbox.domain.port.out.OutboxStorePort;
import java.util.UUID;

public class UpdateProductPriceUseCase { // Sem @Service do Spring para manter o núcleo desacoplado.

    private final OutboxStorePort outboxStorePort;

    public UpdateProductPriceUseCase(OutboxStorePort outboxStorePort) {
        this.outboxStorePort = outboxStorePort;
    }

    public record Result(String eventId, String productId, long newVersion, long priceCents) {}

    public Result execute(String rawProductId, long expectedVersion, long newPriceCents) {
        ProductPriceUpdate command = new ProductPriceUpdate(rawProductId, expectedVersion, newPriceCents); // Valida e sanitiza.
        String eventId = "evt-" + UUID.randomUUID(); // ID único para idempotência no consumidor at-least-once.
        long newVersion = outboxStorePort.updatePriceAndAppendOutbox(command, eventId); // Commit único (produto + outbox).
        return new Result(eventId, command.productId(), newVersion, command.newPriceCents());
    }
}
