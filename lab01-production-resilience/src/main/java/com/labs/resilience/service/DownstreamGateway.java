package com.labs.resilience.service;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;

@Component // Mantido como bean para simular um provedor externo (adquirente/gateway) nos testes de integração.
public class DownstreamGateway {

    private final AtomicInteger calls = new AtomicInteger(); // AtomicInteger evita race condition na contagem sob concorrência.
    private final AtomicBoolean forceFailure = new AtomicBoolean(false); // Chave thread-safe para simular indisponibilidade 503.
    private volatile long latencyMs = 20L; // volatile garante visibilidade imediata da latência entre threads sem lock pesado.

    public String authorize(String idempotencyKey, long amountCents) {
        calls.incrementAndGet(); // Conta cada hit real no gateway: essencial para provar deduplicação e conter retry storm.
        sleepQuietly(latencyMs); // Simula I/O de rede; em produção real, o timeout deve vir do cliente HTTP (socket/connect/read).

        if (forceFailure.get()) {
            throw new IllegalStateException("Gateway 503 Service Unavailable"); // Exceção transitória que dispara Retry/CircuitBreaker.
        }
        return "AUTHORIZED:" + idempotencyKey + ":" + amountCents;
    }

    public void configure(boolean fail, long latencyMs) {
        this.forceFailure.set(fail); // Permite alternar cenários de falha/recuperação em testes sem reiniciar o contexto.
        this.latencyMs = latencyMs;
    }

    public int getCalls() {
        return calls.get();
    }

    public void resetMetrics() {
        calls.set(0); // Isola cada teste para que contagens anteriores não contaminem asserções.
    }

    private void sleepQuietly(long ms) {
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // Nunca engula InterruptedException; restaura a flag para shutdown gracioso.
        }
    }
}
