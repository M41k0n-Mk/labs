package com.labs.outbox.domain.port.out; // Porta de saída: abstrai persistência atômica de agregado + outbox.

import com.labs.outbox.domain.model.ProductPriceUpdate;

public interface OutboxStorePort { // Contrato que o adapter JDBC/PostgreSQL implementa.

    long updatePriceAndAppendOutbox(ProductPriceUpdate command, String eventId); // Retorna nova versão monotônica ou lança conflito.
}
