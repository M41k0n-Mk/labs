package com.labs.outbox.infrastructure.adapter.out; // Adapter JDBC: executa UPDATE otimista e INSERT no outbox na mesma transação.

import com.labs.outbox.domain.model.ProductPriceUpdate;
import com.labs.outbox.domain.port.out.OutboxStorePort;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JdbcOutboxStoreAdapter implements OutboxStorePort {

    private final JdbcTemplate jdbcTemplate;

    public JdbcOutboxStoreAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional // Garante atomicidade entre mutação do produto e registro do evento de outbox.
    public long updatePriceAndAppendOutbox(ProductPriceUpdate command, String eventId) {
        long nextVersion = command.expectedVersion() + 1;
        int updated = jdbcTemplate.update(
                "UPDATE products SET price_cents = ?, version = ?, updated_at = NOW() WHERE product_id = ? AND version = ?",
                command.newPriceCents(), nextVersion, command.productId(), command.expectedVersion()
        ); // Optimistic locking no banco: falha se outra transação alterou a linha antes.
        if (updated == 0) {
            throw new OptimisticLockingFailureException("Version conflict for product " + command.productId());
        }

        String payload = String.format("{"productId":"%s","version":%d,"priceCents":%d}",
                command.productId(), nextVersion, command.newPriceCents()); // Payload enxuto para reduzir WAL e tráfego.
        jdbcTemplate.update(
                "INSERT INTO outbox_events (event_id, aggregate_id, aggregate_version, payload_json, status) VALUES (?, ?, ?, ?, 'PENDING')",
                eventId, command.productId(), nextVersion, payload
        ); // Mesmo commit: nunca há evento órfão nem perda por falha de rede no broker.
        return nextVersion;
    }
}
