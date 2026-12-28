package com.labs.stampede; // Implementação didática BAD vs GOOD contra Cache Stampede.

import java.time.Clock; // Relógio injetável para testes determinísticos de expiração.
import java.util.concurrent.*; // Estruturas concorrentes para single-flight e coordenação de recarga.
import java.util.concurrent.atomic.AtomicInteger; // Contador simples de métricas de stale/hit.

public class CatalogCacheService { // Serviço de cache-aside do catálogo.

    private record CacheEntry(String value, long expiresAtEpochMs, long staleUntilEpochMs) { // Registro imutável com TTL físico e lógico.
        boolean isFresh(long nowMs) { return nowMs < expiresAtEpochMs; } // Ainda válido para leitura direta.
        boolean isStaleUsable(long nowMs) { return nowMs < staleUntilEpochMs; } // Pode servir dado antigo enquanto atualiza em background.
    }

    private final ProductRepository repository; // Fonte da verdade (PostgreSQL).
    private final Clock clock; // Fonte de tempo determinística.
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>(); // Simula cache em memória/Redis.
    private final ConcurrentHashMap<String, CompletableFuture<String>> inFlightLoads = new ConcurrentHashMap<>(); // Coalescing (single-flight) por chave.
    private final AtomicInteger staleServedCount = new AtomicInteger(); // Quantas vezes servimos stale-while-revalidate.

    public CatalogCacheService(ProductRepository repository, Clock clock) { // Injeção explícita de dependências.
        this.repository = repository; // Guarda repositório.
        this.clock = clock; // Guarda relógio.
    }

    // BAD: cache-aside ingênuo. Quando o TTL vence, todas as threads concorrentes disparam no PostgreSQL ao mesmo tempo.
    public String getProductBad(String rawId, long ttlMs) {
        String key = CatalogInputGuard.sanitizeProductId(rawId); // Sanitiza entrada mesmo no BAD para isolar o bug de stampede.
        long now = clock.millis(); // Lê instante atual.
        CacheEntry current = cache.get(key); // Consulta cache.
        if (current != null && current.isFresh(now)) { // Se ainda fresco:
            return current.value(); // Retorna do cache.
        }
        String loaded = repository.findProductById(key); // BUG: sem single-flight; N threads batem no banco simultaneamente.
        cache.put(key, new CacheEntry(loaded, now + ttlMs, now + ttlMs)); // Sem jitter: chaves recarregadas expiram juntas de novo.
        return loaded; // Retorna valor carregado.
    }

    // GOOD: single-flight por chave + TTL com jitter + stale-while-revalidate para absorver picos.
    public String getProductGood(String rawId, long ttlMs, long jitterMs, long staleWindowMs, long waitTimeoutMs) {
        String key = CatalogInputGuard.sanitizeProductId(rawId); // Valida e normaliza a chave antes de qualquer I/O.
        long now = clock.millis(); // Captura tempo atual uma vez por leitura.
        CacheEntry current = cache.get(key); // Tenta leitura rápida no cache.

        if (current != null && current.isFresh(now)) { // Caminho feliz: dado fresco.
            return current.value(); // Pós-condição: zero chamadas ao banco.
        }

        boolean canServeStale = current != null && current.isStaleUsable(now); // Verifica se há versão tolerável para degradação.
        CompletableFuture<String> loader = getOrStartLoader(key, ttlMs, jitterMs, staleWindowMs, now); // Garante 1 recarga por chave.

        if (canServeStale) { // Stale-while-revalidate: entrega resposta rápida enquanto recarga ocorre em background.
            staleServedCount.incrementAndGet(); // Registra métrica de degradação controlada.
            return current.value(); // Evita estourar SLA do usuário durante o pico.
        }

        try {
            return loader.get(waitTimeoutMs, TimeUnit.MILLISECONDS); // Threads sem cache aguardam a recarga compartilhada com timeout.
        } catch (TimeoutException e) {
            throw new CatalogExceptions.StampedeTimeoutException("Timed out waiting for cache reload"); // Falha controlada (evita fila infinita).
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // Restaura flag de interrupção.
            throw new CatalogExceptions.StampedeTimeoutException("Interrupted while waiting for cache reload"); // Encerramento seguro.
        } catch (ExecutionException e) {
            Throwable cause = e.getCause(); // Extrai causa real da falha de recarga.
            if (cause instanceof RuntimeException runtime) {
                throw runtime; // Propaga exceção de domínio sem mascarar.
            }
            throw new CatalogExceptions.StampedeTimeoutException("Cache reload failed"); // Fallback seguro.
        }
    }

    private CompletableFuture<String> getOrStartLoader(String key, long ttlMs, long jitterMs, long staleWindowMs, long now) {
        CompletableFuture<String> newFuture = new CompletableFuture<>(); // Representa a recarga em voo para esta chave.
        CompletableFuture<String> existing = inFlightLoads.putIfAbsent(key, newFuture); // Operação atômica: só 1 thread vence.
        if (existing != null) { // Outra thread já está carregando essa chave:
            return existing; // Reaproveita o mesmo future (single-flight).
        }

        CompletableFuture.supplyAsync(() -> repository.findProductById(key)) // Executa a consulta real ao banco uma única vez.
                .whenComplete((value, error) -> { // Garante limpeza do mapa em voo em sucesso ou falha.
                    inFlightLoads.remove(key, newFuture); // Remove apenas se ainda for este future (evita race de substituição).
                    if (error != null) {
                        newFuture.completeExceptionally(error); // Libera threads aguardando com o erro.
                        return;
                    }
                    long jitter = jitterMs > 0 ? ThreadLocalRandom.current().nextLong(0, jitterMs + 1) : 0L; // Espalha expirações futuras.
                    long freshUntil = clock.millis() + ttlMs + jitter; // Novo TTL físico com jitter.
                    long staleUntil = freshUntil + Math.max(0L, staleWindowMs); // Janela extra para stale-while-revalidate.
                    cache.put(key, new CacheEntry(value, freshUntil, staleUntil)); // Atualiza cache atomicamente.
                    newFuture.complete(value); // Libera todas as threads coalescidas com o mesmo valor.
                });

        return newFuture; // Retorna future da recarga iniciada.
    }

    public int getStaleServedCount() { // Expõe métrica para testes e observabilidade.
        return staleServedCount.get(); // Leitura atômica.
    }
}
