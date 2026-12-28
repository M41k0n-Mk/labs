package com.labs.resilience; // Pacote raiz para garantir que o @SpringBootApplication escaneie api, service e config.

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication // Habilita auto-configuração (Web, Actuator, Resilience4j) sem XML manual.
public class ResilienceLabApplication {
    public static void main(String[] args) {
        SpringApplication.run(ResilienceLabApplication.class, args); // Sobe o contexto e expõe /actuator/* para health/métricas.
    }
}
