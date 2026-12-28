package com.labs.catalog; // Teste de slice web isolando o Redis via mock para rodar rápido em CI.

import com.labs.catalog.domain.model.ProductCatalogItem;
import com.labs.catalog.domain.port.out.CatalogCachePort;
import com.labs.catalog.infrastructure.adapter.in.web.CatalogController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.Optional;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = CatalogController.class) // Carrega apenas o controller e o @RestControllerAdvice, mantendo o teste rápido e determinístico.
class CatalogControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private CatalogCachePort cachePort; // Evita dependência de instância Redis viva durante a validação HTTP.

    @Test
    void returnsBadRequestOnUnsafeProductId() throws Exception {
        // Caracteres de traversal/controle devem falhar na validação do domínio antes de acessar o cache.
        mockMvc.perform(get("/api/v1/catalog/products/..%2Fetc%2Fpasswd"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnsFreshItemWithStaleHeaderFalse() throws Exception {
        // Garante que o header X-Cache-Stale reflita o estado real do item retornado pela porta de cache.
        when(cachePort.findFresh("sku-1")).thenReturn(
                Optional.of(new ProductCatalogItem("sku-1", "Item 1", 1000L, false))
        );
        mockMvc.perform(get("/api/v1/catalog/products/sku-1"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Cache-Stale", "false"));
    }
}
