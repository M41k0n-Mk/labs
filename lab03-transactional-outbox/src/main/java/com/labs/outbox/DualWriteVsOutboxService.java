package com.labs.outbox; // Compara dual-write ingênuo vs Transactional Outbox + versão monotônica no cache.

import java.util.*; // Estruturas para simular tabelas e fila de outbox.
import java.util.concurrent.ConcurrentHashMap; // Armazenamento thread-safe para simulação em memória.
import java.util.concurrent.atomic.AtomicLong; // Gerador simples de eventId determinístico.

public class DualWriteVsOutboxService { // Serviço de domínio/aplicação do Lab 03.

    private record ProductRow(long priceCents, long version) {} // Representa linha do PostgreSQL com coluna de optimistic locking.
    private record CacheEntry(long priceCents, long version) {} // Entrada versionada no Redis para rejeitar eventos fora de ordem.

    private final ConcurrentHashMap<String, ProductRow> dbProducts = new ConcurrentHashMap<>(); // Tabela products simulada.
    private final ConcurrentHashMap<String, CacheEntry> redisCache = new ConcurrentHashMap<>(); // Cache Redis simulado.
    private final List<OutboxEvent> pendingOutbox = Collections.synchronizedList(new ArrayList<>()); // Tabela outbox_events simulada.
    private final AtomicLong eventSeq = new AtomicLong(0); // Sequência auxiliar para IDs de evento.

    private boolean failCacheOnDualWrite = false; // Flag para simular falha do Redis/broker após o commit do banco.

    public void seedProduct(String rawId, long priceCents, long version) { // Inicializa estado base nos testes.
        String id = OutboxInputGuard.sanitizeAggregateId(rawId); // Sanitiza chave.
        long validPrice = OutboxInputGuard.validatePriceCents(priceCents); // Valida preço.
        dbProducts.put(id, new ProductRow(validPrice, version)); // Grava no banco.
        redisCache.put(id, new CacheEntry(validPrice, version)); // Grava no cache.
    }

    public void setFailCacheOnDualWrite(boolean fail) { // Permite reproduzir o bug clássico de dual-write.
        this.failCacheOnDualWrite = fail; // Atualiza flag de falha.
    }

    // BAD: dual-write sem transação atômica e sem optimistic locking.
    // Se o Redis falhar após o update do banco, o estado fica divergente e nenhum evento foi registrado para recuperação.
    public void updateBad(String rawId, long newPriceCents) {
        String id = OutboxInputGuard.sanitizeAggregateId(rawId); // Valida entrada.
        long price = OutboxInputGuard.validatePriceCents(newPriceCents); // Valida preço.
        ProductRow current = dbProducts.getOrDefault(id, new ProductRow(0L, 0L)); // Lê estado atual.
        dbProducts.put(id, new ProductRow(price, current.version() + 1)); // BUG: sobrescreve sem checar versão concorrente.

        if (failCacheOnDualWrite) { // Simula queda/timeout do Redis logo após commit no PostgreSQL.
            throw new IllegalStateException("Redis write failed after DB commit"); // Deixa DB e Redis dessincronizados.
        }
        redisCache.put(id, new CacheEntry(price, current.version() + 1)); // Atualização direta sem outbox.
    }

    // GOOD (escrita): valida versão esperada (optimistic locking) e grava DB + Outbox atomicamente.
    public OutboxEvent updateGood(String rawId, long expectedVersion, long newPriceCents) {
        String id = OutboxInputGuard.sanitizeAggregateId(rawId); // Sanitiza agregado.
        long price = OutboxInputGuard.validatePriceCents(newPriceCents); // Valida invariante.
        ProductRow current = dbProducts.getOrDefault(id, new ProductRow(0L, 0L)); // Lê versão vigente.

        if (current.version() != expectedVersion) { // Garante que ninguém alterou o registro entre leitura e escrita.
            throw new OutboxExceptions.VersionConflictException("Expected version " + expectedVersion + " but found " + current.version()); // Falha em conflito.
        }

        long nextVersion = current.version() + 1; // Incrementa versão monotônica.
        dbProducts.put(id, new ProductRow(price, nextVersion)); // Atualiza agregado no banco.
        OutboxEvent event = new OutboxEvent("evt-" + eventSeq.incrementAndGet(), id, nextVersion, price); // Cria evento com versão.
        pendingOutbox.add(event); // Na mesma transação real (@Transactional), vai para outbox_events.
        return event; // Retorna evento para publicação assíncrona.
    }

    // GOOD (consumidor at-least-once): rejeita duplicatas e eventos fora de ordem usando versão monotônica.
    public boolean applyEventToCache(OutboxEvent event) { // Retorna true se aplicado, false se descartado por ser stale/duplicado.
        String id = OutboxInputGuard.sanitizeAggregateId(event.aggregateId()); // Garante chave segura no consumidor.
        CacheEntry current = redisCache.get(id); // Lê versão atualmente no Redis.
        if (current != null && event.version() <= current.version()) { // Evento antigo ou repetido não pode sobrescrever estado mais novo.
            return false; // Descarta com segurança (idempotência + ordenação por versão).
        }
        redisCache.put(id, new CacheEntry(event.priceCents(), event.version())); // Atualiza cache para a versão mais recente.
        return true; // Aplicado.
    }

    public List<OutboxEvent> drainPendingOutbox() { // Simula relay lendo e drenando eventos pendentes.
        synchronized (pendingOutbox) { // Protege drenagem concorrente no teste.
            List<OutboxEvent> copy = List.copyOf(pendingOutbox); // Snapshot imutável.
            pendingOutbox.clear(); // Marca como drenado.
            return copy; // Retorna lote.
        }
    }

    public long getDbPrice(String id) { return dbProducts.get(id).priceCents(); } // Consulta banco.
    public long getCachePrice(String id) { return redisCache.get(id).priceCents(); } // Consulta cache.
    public long getCacheVersion(String id) { return redisCache.get(id).version(); } // Consulta versão no cache.
}
