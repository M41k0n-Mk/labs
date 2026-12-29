package com.labs.outbox; // Pacote raiz para component scan das camadas hexagonal e web.

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication // Habilita auto-configuração JDBC, Flyway, Web e Actuator.
public class OutboxProdApplication {
    public static void main(String[] args) {
        SpringApplication.run(OutboxProdApplication.class, args); // Inicializa aplicação.
    }
}
