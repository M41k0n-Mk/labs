package com.labs.outbox; // Evento imutável gravado na tabela outbox dentro da transação do agregado.

public record OutboxEvent(String eventId, String aggregateId, long version, long priceCents) {} // Record evita mutação acidental após persistência.
