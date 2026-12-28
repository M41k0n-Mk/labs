package com.labs.resilience.service;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Service;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

@Service
public class PaymentResilienceService {

    private final DownstreamGateway gateway;
    // Em produção distribuída, substitua este mapa em memória por Redis/DB com TTL e constraint única (evita duplicidade entre instâncias).
    private final ConcurrentHashMap<String, String> idempotencyStore = new ConcurrentHashMap<>();
    private final AtomicInteger fallbackQueueCount = new AtomicInteger(); // Métrica local simulando publicação na fila SQS de fallback.

    public PaymentResilienceService(DownstreamGateway gateway) {
        this.gateway = gateway; // Injeção por construtor facilita testes e deixa dependências explícitas.
    }

    // Fluxo ruim (anti-pattern): sem idempotência, sem backoff/jitter e sem disjuntor.
    // Se o timeout ocorrer após o gateway confirmar a cobrança, o retry duplica o débito.
    public String chargeBad(String key, long amountCents, int maxRetries) {
        RuntimeException lastError = null;
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                return gateway.authorize(key, amountCents);
            } catch (RuntimeException ex) {
                lastError = ex; // Loop imediato agrava incidentes e esgota threads em cascata.
            }
        }
        throw lastError;
    }

    // Fluxo bom: deduplicação por chave + CircuitBreaker/Retry configurados no YAML + fallback para fila de reconciliação.
    // Atenção à ordem de proxies do Spring/Resilience4j: se precisar de controle fino de ordem entre Retry e CircuitBreaker,
    // configure explicitamente a prioridade dos aspects ou componha via Decorator/Programmatic API.
    @CircuitBreaker(name = "paymentGateway", fallbackMethod = "fallbackQueue")
    @Retry(name = "paymentGateway", fallbackMethod = "fallbackQueue")
    public String chargeGood(String key, long amountCents) {
        String cached = idempotencyStore.get(key);
        if (cached != null) {
            return cached; // Evita re-executar cobrança quando o cliente reenvia a mesma Idempotency-Key.
        }

        String result = gateway.authorize(key, amountCents);
        idempotencyStore.putIfAbsent(key, result); // putIfAbsent reduz corrida em relação a put direto na mesma chave.
        return result;
    }

    @SuppressWarnings("unused") // Chamado via reflexão pelo Resilience4j quando o circuito abre ou esgotam as tentativas.
    private String fallbackQueue(String key, long amountCents, Throwable ex) {
        fallbackQueueCount.incrementAndGet(); // Em produção, envie o payload para aws_sqs_queue.payment_fallback_queue.
        String fallbackResponse = "QUEUED_FOR_RECONCILIATION:" + key;
        // Persiste o fallback para impedir que retries subsequentes inundem a fila SQS com a mesma transação.
        idempotencyStore.putIfAbsent(key, fallbackResponse);
        return fallbackResponse;
    }

    public int getFallbackQueueCount() {
        return fallbackQueueCount.get();
    }
}
