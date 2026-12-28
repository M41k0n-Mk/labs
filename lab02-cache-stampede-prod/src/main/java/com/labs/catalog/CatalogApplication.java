package com.labs.catalog; // Pacote raiz para habilitar o component scan das camadas hexagonal/web.

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication // Agrega @Configuration, @EnableAutoConfiguration e @ComponentScan.
public class CatalogApplication {
    public static void main(String[] args) {
        SpringApplication.run(CatalogApplication.class, args); // Inicializa contexto HTTP, Redis e Actuator.
    }
}
