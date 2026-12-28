package com.labs.retry; // Mesmo pacote do Lab 01 para manter o laboratório isolado.

import java.time.Clock; // Abstrai o relógio para facilitar testes determinísticos de tempo (OPEN -> HALF_OPEN).

public class SimpleCircuitBreaker {

    public enum State {
        CLOSED,    // Estado normal: chamadas passam para o downstream e falhas são contabilizadas.
        OPEN,      // Circuito aberto: bloqueia chamadas imediatamente (fail-fast) sem tocar no downstream.
        HALF_OPEN  // Teste de recuperação: deixa passar um número limitado de sondas para ver se o serviço voltou.
    }

    private final int failureThreshold;      // Quantidade de falhas consecutivas em CLOSED para abrir o circuito.
    private final long openDurationMs;       // Tempo em ms que o circuito fica OPEN antes de ir para HALF_OPEN.
    private final int halfOpenMaxCalls;      // Máximo de chamadas de teste permitidas em HALF_OPEN.
    private final Clock clock;               // Fonte de tempo injetada (evita depender de System.currentTimeMillis solto).

    private State state = State.CLOSED;      // Começa fechado (fluxo normal).
    private int consecutiveFailures = 0;     // Contador de falhas em sequência no estado CLOSED.
    private long openedAtMs = 0L;            // Instante em que o circuito entrou em OPEN.
    private int halfOpenInFlight = 0;      // Quantas chamadas de sondagem já entraram em HALF_OPEN.
    private int halfOpenSuccesses = 0;     // Quantas sondagens tiveram sucesso em HALF_OPEN.

    public SimpleCircuitBreaker(int failureThreshold, long openDurationMs, int halfOpenMaxCalls, Clock clock) {
        this.failureThreshold = failureThreshold;   // Define o gatilho de abertura.
        this.openDurationMs = openDurationMs;       // Define a janela de respiro do downstream.
        this.halfOpenMaxCalls = halfOpenMaxCalls;  // Limita o tráfego de prova na recuperação.
        this.clock = clock;                         // Guarda o relógio usado nas transições.
    }

    // Decide se a requisição atual pode tentar o downstream ou deve fazer fail-fast.
    public synchronized boolean allowRequest() {
        long now = clock.millis(); // Lê o tempo atual de forma sincronizada com o estado.

        if (state == State.OPEN) {
            if (now - openedAtMs >= openDurationMs) { // Já passou a janela de espera?
                state = State.HALF_OPEN;              // Transiciona para HALF_OPEN para testar recuperação.
                halfOpenInFlight = 0;                 // Zera sondas em andamento.
                halfOpenSuccesses = 0;                // Zera sucessos da fase de teste.
            } else {
                return false; // Ainda em OPEN: bloqueia na hora sem gastar thread/conexão no downstream.
            }
        }

        if (state == State.HALF_OPEN) {
            if (halfOpenInFlight >= halfOpenMaxCalls) { // Já atingiu o limite de sondas?
                return false; // Evita derrubar o serviço recém-recuperado com tráfego total de uma vez.
            }
            halfOpenInFlight++; // Reserva uma vaga de chamada de teste.
            return true;        // Permite a sonda passar.
        }

        return true; // Em CLOSED: fluxo normal liberado.
    }

    // Registra sucesso da chamada para fechar o circuito se estava em recuperação.
    public synchronized void recordSuccess() {
        if (state == State.HALF_OPEN) {
            halfOpenInFlight = Math.max(0, halfOpenInFlight - 1); // Libera a vaga da sonda.
            halfOpenSuccesses++; // Contabiliza mais um sucesso de recuperação.
            if (halfOpenSuccesses >= halfOpenMaxCalls) { // Recuperação confirmada?
                state = State.CLOSED;        // Fecha o circuito e volta ao tráfego normal.
                consecutiveFailures = 0;     // Limpa o histórico de falhas anteriores.
            }
            return;
        }
        consecutiveFailures = 0; // Em CLOSED, um sucesso zera a sequência de falhas.
    }

    // Registra falha (timeout ou exceção) e abre o circuito se ultrapassar o limiar.
    public synchronized void recordFailure() {
        long now = clock.millis(); // Marca o momento da falha.

        if (state == State.HALF_OPEN) {
            halfOpenInFlight = Math.max(0, halfOpenInFlight - 1); // Libera a vaga da sonda que falhou.
            state = State.OPEN;          // Falhou no teste: reabre imediatamente para proteger o sistema.
            openedAtMs = now;            // Reinicia o cronômetro de espera.
            halfOpenSuccesses = 0;       // Reseta sucessos parciais.
            return;
        }

        consecutiveFailures++; // Incrementa falhas consecutivas em CLOSED.
        if (consecutiveFailures >= failureThreshold) { // Atingiu o limite tolerável?
            state = State.OPEN; // Abre o disjuntor.
            openedAtMs = now;   // Salva quando abriu para calcular o cooldown.
        }
    }

    public synchronized State getState() {
        return state; // Expõe o estado atual para logs, métricas e testes JUnit.
    }
}
