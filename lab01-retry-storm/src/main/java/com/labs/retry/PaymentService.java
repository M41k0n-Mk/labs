package com.labs.retry;

import java.util.concurrent.ExecutionException; // ExecutorService, Future, TimeoutException, ThreadLocalRandom.
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class PaymentService {
    private final DownstreamClient downstream;       // Dependência externa que pode ficar lenta ou falhar.
    private final SimpleCircuitBreaker circuitBreaker; // Disjuntor que protege o downstream e as threads.

    public PaymentService(DownstreamClient downstream, SimpleCircuitBreaker circuitBreaker) {
        this.downstream = downstream;             // Injeta o cliente downstream.
        this.circuitBreaker = circuitBreaker;     // Injeta o circuit breaker (facilita testes e reuso).
    }

    public String chargeBad(String id, int maxRetries) {
        RuntimeException last = null; // Armazena a última falha para relançar.
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                return downstream.call(id); // Sem timeout, sem backoff e sem circuit breaker.
            } catch (RuntimeException ex) {
                last = ex; // Tenta novamente imediatamente em loop.
            }
        }
        throw last;
    }

    // GOOD: Circuit Breaker por fora + timeout por tentativa + retry com backoff e jitter.
    public String chargeGood(String id, int maxRetries, long timeoutMs) {
        if (!circuitBreaker.allowRequest()) { // Verifica estado (OPEN / limite de HALF_OPEN) antes de alocar trabalho.
            return "FALLBACK_CIRCUIT_OPEN:" + id; // Fail-fast: não toca no downstream nem espera timeout.
        }

        ExecutorService pool = Executors.newSingleThreadExecutor(); // Isola execução para aplicar timeout por tentativa.
        try {
            for (int attempt = 0; attempt <= maxRetries; attempt++) {
                Future<String> future = pool.submit(() -> downstream.call(id)); // Dispara chamada assíncrona.
                try {
                    String response = future.get(timeoutMs, TimeUnit.MILLISECONDS); // Corta chamadas lentas.
                    circuitBreaker.recordSuccess(); // Notifica sucesso para fechar/manter CLOSED.
                    return response; // Retorna resposta válida do downstream.
                } catch (TimeoutException | ExecutionException e) {
                    future.cancel(true); // Cancela a tarefa travada para não desperdiçar recurso.
                    circuitBreaker.recordFailure(); // Conta falha no disjuntor (pode abrir o circuito).

                    if (!circuitBreaker.allowRequest()) { // Se acabou de abrir em HALF_OPEN ou atingiu o limite, para o retry!
                        return "FALLBACK_CIRCUIT_OPEN:" + id; // Evita que o retry anule o circuit breaker.
                    }
                    if (attempt == maxRetries) {
                        return "FALLBACK_QUEUED:" + id; // Esgotou tentativas em CLOSED: degradação graciosa.
                    }

                    long jitter = ThreadLocalRandom.current().nextLong(20, 80); // Ruído aleatório contra sincronização.
                    long backoff = (long) Math.pow(2, attempt) * 50 + jitter; // Backoff exponencial + jitter.
                    Thread.sleep(backoff); // Aguarda antes da próxima tentativa.
                }
            }
            return "FALLBACK_QUEUED:" + id; // Fallback defensivo.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // Restaura flag de interrupção da thread.
            return "FALLBACK_QUEUED:" + id; // Retorna fallback seguro.
        } finally {
            pool.shutdownNow(); // Encerra o executor ao sair do método.
        }
    }
}
