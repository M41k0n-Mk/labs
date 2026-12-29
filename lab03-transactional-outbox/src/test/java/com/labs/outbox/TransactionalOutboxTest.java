package com.labs.outbox; // Testes determinísticos de dual-write, optimistic locking e eventos fora de ordem.

import org.junit.jupiter.api.Test; // Anotação JUnit 5.
import static org.assertj.core.api.Assertions.*; // Asserções fluentes AssertJ.

class TransactionalOutboxTest { // Suíte do Lab 03.

    @Test
    void dualWriteLeavesDbAndCacheOutOfSyncOnFailure() { // Prova o problema do dual-write sem outbox.
        var service = new DualWriteVsOutboxService(); // Instância limpa.
        service.seedProduct("sku-10", 1000L, 1L); // Estado inicial consistente.
        service.setFailCacheOnDualWrite(true); // Simula falha do Redis após commit no banco.

        assertThatThrownBy(() -> service.updateBad("sku-10", 2000L)) // Escrita falha no cache.
                .isInstanceOf(IllegalStateException.class); // Exceção propagada.

        assertThat(service.getDbPrice("sku-10")).isEqualTo(2000L); // Banco já mudou.
        assertThat(service.getCachePrice("sku-10")).isEqualTo(1000L); // Cache ficou defasado.
    }

    @Test
    void optimisticLockRejectsConcurrentStaleWrite() { // Garante que duas escritas na mesma versão não se atropelam.
        var service = new DualWriteVsOutboxService(); // Instância limpa.
        service.seedProduct("sku-10", 1000L, 1L); // Versão 1.

        service.updateGood("sku-10", 1L, 1500L); // Primeira escrita avança para versão 2.

        assertThatThrownBy(() -> service.updateGood("sku-10", 1L, 9999L)) // Segunda escrita com versão antiga falha.
                .isInstanceOf(OutboxExceptions.VersionConflictException.class); // Conflito explícito.
    }

    @Test
    void consumerIgnoresDuplicateAndOutOfOrderEvents() { // Prova idempotência e proteção contra regressão de versão no Redis.
        var service = new DualWriteVsOutboxService(); // Instância limpa.
        service.seedProduct("sku-10", 1000L, 1L); // Cache na versão 1.

        OutboxEvent v3 = new OutboxEvent("evt-3", "sku-10", 3L, 3000L); // Evento mais novo chega primeiro.
        OutboxEvent v2Stale = new OutboxEvent("evt-2", "sku-10", 2L, 2000L); // Evento atrasado (fora de ordem).

        assertThat(service.applyEventToCache(v3)).isTrue(); // Aplica v3.
        assertThat(service.applyEventToCache(v2Stale)).isFalse(); // Descarta v2 para não ressuscitar preço antigo.
        assertThat(service.applyEventToCache(v3)).isFalse(); // Descarta duplicata exata.

        assertThat(service.getCachePrice("sku-10")).isEqualTo(3000L); // Valor final íntegro.
        assertThat(service.getCacheVersion("sku-10")).isEqualTo(3L); // Versão preservada.
    }

    @Test
    void sanitizesInputAndBlocksLogInjection() { // Valida higienização na borda.
        assertThat(OutboxInputGuard.sanitizeAggregateId("  sku-10\r\nFORGED  ")).isEqualTo("sku-10FORGED"); // Remove CR/LF.
        assertThatThrownBy(() -> OutboxInputGuard.validatePriceCents(-50L)) // Bloqueia preço negativo.
                .isInstanceOf(OutboxExceptions.InvalidAggregateException.class); // Exceção de domínio.
    }
}
