package com.labs.stampede; // Testes determinísticos de sanitização, concorrência e expiração.

import org.junit.jupiter.api.Test; // Anotação JUnit 5.
import java.time.Clock; // Relógio base.
import java.time.Instant; // Marco temporal.
import java.time.ZoneId; // Fuso horário.
import java.time.ZoneOffset; // UTC fixo.
import java.util.ArrayList; // Coleta futures de threads concorrentes.
import java.util.List; // Lista de resultados.
import java.util.concurrent.*; // ExecutorService e CountDownLatch para simular flash sale.
import java.util.concurrent.atomic.AtomicLong; // Relógio mutável thread-safe.

import static org.assertj.core.api.Assertions.*; // Asserções fluentes AssertJ.

class CacheStampedeTest { // Suíte do Lab 02.

    static final class MutableClock extends Clock { // Relógio determinístico compatível com Java 21.
        private final AtomicLong millis; // Timestamp mutável em ms.
        private final ZoneId zone; // Fuso associado.

        MutableClock(long startMs) { this(startMs, ZoneOffset.UTC); } // Padrão UTC.
        private MutableClock(long startMs, ZoneId zone) { this.millis = new AtomicLong(startMs); this.zone = zone; } // Construtor interno.
        void advanceMs(long delta) { millis.addAndGet(delta); } // Avança tempo sem dormir no teste.
        @Override public ZoneId getZone() { return zone; } // Retorna zona.
        @Override public Clock withZone(ZoneId zone) { return new MutableClock(millis.get(), zone); } // Respeita contrato Clock.
        @Override public Instant instant() { return Instant.ofEpochMilli(millis.get()); } // Converte para Instant.
        @Override public long millis() { return millis.get(); } // Retorna ms atuais.
    }

    @Test
    void sanitizesValidKeyAndRejectsLogInjection() { // Garante higienização e fail-fast na borda.
        assertThat(CatalogInputGuard.sanitizeProductId("  sku-99\nFAKE_LOG  ")).isEqualTo("sku-99FAKE_LOG"); // Remove quebra de linha/espaços.
        assertThatThrownBy(() -> CatalogInputGuard.sanitizeProductId("../etc/passwd")) // Bloqueia path/caracteres inválidos.
                .isInstanceOf(CatalogExceptions.InvalidProductKeyException.class); // Confirma exceção de domínio.
    }

    @Test
    void badCacheCausesStampedeUnderConcurrentMisses() throws Exception { // Demonstra o problema real do cache-aside ingênuo.
        var repo = new ProductRepository(30L); // Banco com 30ms de latência.
        var clock = new MutableClock(10_000L); // Tempo fixo.
        var service = new CatalogCacheService(repo, clock); // Serviço em teste.

        int threads = 30; // Simula pico concorrente.
        ExecutorService pool = Executors.newFixedThreadPool(threads); // Pool de threads concorrentes.
        CountDownLatch startGate = new CountDownLatch(1); // Dispara todas as threads no mesmo instante.
        List<Future<String>> futures = new ArrayList<>(); // Guarda respostas.

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                startGate.await(); // Aguarda largada.
                return service.getProductBad("sku-hot-1", 60_000L); // Todos encontram cache vazio.
            }));
        }
        startGate.countDown(); // Libera a boiada.
        for (Future<String> f : futures) { f.get(5, TimeUnit.SECONDS); } // Aguarda conclusão.
        pool.shutdown(); // Encerra pool.

        assertThat(repo.getDbQueries()).isGreaterThan(1); // Prova: stampede multiplicou consultas ao banco.
    }

    @Test
    void goodCacheCoalescesConcurrentMissesAndServesStaleAfterExpiry() throws Exception { // Prova single-flight + SWR.
        var repo = new ProductRepository(40L); // Banco com latência perceptível.
        var clock = new MutableClock(10_000L); // Tempo inicial.
        var service = new CatalogCacheService(repo, clock); // Serviço protegido.

        int threads = 30; // 30 leituras simultâneas no mesmo produto.
        ExecutorService pool = Executors.newFixedThreadPool(threads); // Pool concorrente.
        CountDownLatch startGate = new CountDownLatch(1); // Sincroniza largada.
        List<Future<String>> futures = new ArrayList<>(); // Resultados.

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                startGate.await(); // Espera largada.
                return service.getProductGood("sku-hot-1", 1_000L, 0L, 5_000L, 2_000L); // TTL 1s, stale +5s.
            }));
        }
        startGate.countDown(); // Dispara requisições.
        for (Future<String> f : futures) {
            assertThat(f.get(5, TimeUnit.SECONDS)).startsWith("PRODUCT:sku-hot-1:"); // Todas recebem dado consistente.
        }
        pool.shutdown(); // Encerra pool.

        assertThat(repo.getDbQueries()).isEqualTo(1); // Prova: 30 misses viraram apenas 1 query no banco.

        clock.advanceMs(1_500L); // Expira TTL fresco (1s), mas continua dentro da janela stale (+5s).
        String staleValue = service.getProductGood("sku-hot-1", 1_000L, 0L, 5_000L, 2_000L); // Serve stale e dispara recarga em background.
        assertThat(staleValue).startsWith("PRODUCT:sku-hot-1:"); // Sem erro para o usuário.
        assertThat(service.getStaleServedCount()).isEqualTo(1); // Métrica de SWR confirmada.
    }
}
