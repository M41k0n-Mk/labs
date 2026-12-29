package com.labs.outbox; // Teste de slice web validando contratos 202, 400 e 409 sem depender de Postgres real.

import com.labs.outbox.domain.port.out.OutboxStorePort;
import com.labs.outbox.infrastructure.adapter.in.web.ProductPriceController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ProductPriceController.class) // Valida controller e @RestControllerAdvice de forma determinística.
class ProductPriceControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private OutboxStorePort outboxStorePort;

    @Test
    void acceptsValidPriceUpdate() throws Exception {
        when(outboxStorePort.updatePriceAndAppendOutbox(any(), any())).thenReturn(2L);
        mockMvc.perform(put("/api/v1/products/sku-100/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"expectedVersion":1,"newPriceCents":2500}"))
                .andExpect(status().isAccepted());
    }

    @Test
    void returnsConflictOnVersionMismatch() throws Exception {
        when(outboxStorePort.updatePriceAndAppendOutbox(any(), any()))
                .thenThrow(new OptimisticLockingFailureException("conflict"));
        mockMvc.perform(put("/api/v1/products/sku-100/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"expectedVersion":1,"newPriceCents":2500}"))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsUnsafeProductId() throws Exception {
        mockMvc.perform(put("/api/v1/products/..%2Fetc%2Fpasswd/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"expectedVersion":1,"newPriceCents":2500}"))
                .andExpect(status().isBadRequest());
    }
}
