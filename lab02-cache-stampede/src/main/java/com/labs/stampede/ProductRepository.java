package com.labs.stampede; // Simula a camada de leitura do PostgreSQL para medir pressão sob cache miss.

import java.util.concurrent.atomic.AtomicInteger; // Contador thread-safe para auditar quantas queries bateram no banco.

public class ProductRepository { // Repositório simulado de leitura.

    private final AtomicInteger dbQueries = new AtomicInteger(); // Mede o impacto real do cache stampede.
    private final long queryLatencyMs; // Latência artificial de leitura no banco.

    public ProductRepository(long queryLatencyMs) { // Injeta latência para reproduzir cenários de pico.
        this.queryLatencyMs = queryLatencyMs; // Armazena latência configurada.
    }

    public String findProductById(String productId) { // Consulta "pesada" no banco principal.
        dbQueries.incrementAndGet(); // Registra cada hit real no banco.
        if (queryLatencyMs > 0) { // Evita sleep desnecessário em testes instantâneos.
            try {
                Thread.sleep(queryLatencyMs); // Simula I/O de disco/lock sob contenção.
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); // Preserva sinal de interrupção da thread.
            }
        }
        return "PRODUCT:" + productId + ":v" + dbQueries.get(); // Retorna payload versionado para observar recargas.
    }

    public int getDbQueries() { // Retorna total de consultas executadas no banco.
        return dbQueries.get(); // Leitura atômica.
    }
}
