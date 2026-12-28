package com.labs.retry; // Pacote lógico do Lab 01 (isolamento de domínio).

import java.util.concurrent.atomic.AtomicInteger; // Contador thread-safe para medir quantas chamadas reais ocorreram.

public class DownstreamClient {
    private final AtomicInteger calls = new AtomicInteger(); // Evita race condition quando várias threads chamam call() ao mesmo tempo.
    private final long latencyMs; // Latência artificial (em ms) para simular rede lenta ou gargalo no destino.
    private final boolean failAlways; // Flag para forçar falha (503/timeout) e testar resiliência.

    public DownstreamClient(long latencyMs, boolean failAlways) {
        this.latencyMs = latencyMs; // Guarda a latência configurada no cenário.
        this.failAlways = failAlways; // Guarda se o serviço deve falhar sempre.
    }

    public String call(String payload) {
        calls.incrementAndGet(); // Incrementa atomicamente o total de requisições que chegaram ao downstream.
        try {
            Thread.sleep(latencyMs); // Simula o tempo de processamento/rede bloqueando a thread atual.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // Restaura a flag de interrupção (boa prática de concorrência em Java).
            throw new RuntimeException("Interrupted", e); // Aborta a chamada se a thread foi cancelada (ex.: por timeout).
        }
        if (failAlways) {
            throw new RuntimeException("Downstream 503/timeout"); // Simula erro transitório/indisponibilidade do destino.
        }
        return "OK:" + payload; // Retorno normal quando não há falha.
    }

    public int getCalls() {
        return calls.get(); // Permite o teste JUnit validar se houve multiplicação de chamadas (retry storm).
    }
}
