package com.labs.resilience.api;

import com.labs.resilience.service.PaymentResilienceService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments") // Versionamento explícito na URL evita quebras abruptas em consumidores externos.
public class PaymentController {

    private final PaymentResilienceService service;

    public PaymentController(PaymentResilienceService service) {
        this.service = service;
    }

    @PostMapping("/bad") // Endpoint de comparação: expõe o risco de retry cego sem proteção de borda.
    public ResponseEntity> payBad(
            @RequestHeader("Idempotency-Key") String key, // Recebido no header, mas ignorado no serviço ruim para evidenciar o bug.
            @RequestParam(defaultValue = "1000") long amountCents,
            @RequestParam(defaultValue = "3") int retries
    ) {
        String status = service.chargeBad(key, amountCents, retries);
        return ResponseEntity.ok(Map.of("mode", "bad", "status", status));
    }

    @PostMapping("/good") // Endpoint resiliente: combina idempotência, Resilience4j e degradação controlada.
    public ResponseEntity> payGood(
            @RequestHeader("Idempotency-Key") String key, // Obrigatório em operações de escrita financeira para permitir replay seguro.
            @RequestParam(defaultValue = "1000") long amountCents
    ) {
        String status = service.chargeGood(key, amountCents);
        // 202 Accepted comunica ao cliente que o pedido foi aceito e pode estar em reconciliação assíncrona (não garante débito síncrono).
        return ResponseEntity.accepted().body(Map.of("mode", "good", "status", status));
    }
}
