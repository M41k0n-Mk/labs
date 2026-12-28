package com.labs.resilience;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.labs.resilience.service.DownstreamGateway;

@SpringBootTest // Sobe o contexto completo (incluindo propriedades do Resilience4j) para validar a integração real dos beans.
@AutoConfigureMockMvc
class PaymentResilienceIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private DownstreamGateway gateway;

    @BeforeEach
    void setup() {
        gateway.resetMetrics();
        gateway.configure(false, 5L); // Garante estado inicial previsível sem vazamento entre cenários.
    }

    @Test
    void goodEndpointIsIdempotentOnSameKey() throws Exception {
        // Primeira chamada autoriza no gateway.
        mockMvc.perform(post("/api/v1/payments/good")
                        .header("Idempotency-Key", "idem-100")
                        .param("amountCents", "2500"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("AUTHORIZED:idem-100:2500"));

        // Reenvio com a mesma chave deve reutilizar o resultado sem cobrar duas vezes.
        mockMvc.perform(post("/api/v1/payments/good")
                        .header("Idempotency-Key", "idem-100")
                        .param("amountCents", "2500"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("AUTHORIZED:idem-100:2500"));

        assertEquals(1, gateway.getCalls()); // Prova que a idempotência bloqueou a chamada duplicada ao gateway.
    }

    @Test
    void goodEndpointFallsBackWhenGatewayFails() throws Exception {
        gateway.configure(true, 5L); // Simula indisponibilidade (503) para validar degradação em vez de 500 em cascata.

        mockMvc.perform(post("/api/v1/payments/good")
                        .header("Idempotency-Key", "idem-200")
                        .param("amountCents", "5000"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("QUEUED_FOR_RECONCILIATION:idem-200"));
    }
}
