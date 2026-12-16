package ua.kpi.pastushenko.cosmocats.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ua.kpi.pastushenko.cosmocats.api.controller.ProductController;
import ua.kpi.pastushenko.cosmocats.application.service.ProductService;
import ua.kpi.pastushenko.cosmocats.config.ApiConfiguration;
import ua.kpi.pastushenko.cosmocats.config.LocalSecurityConfiguration;
import ua.kpi.pastushenko.cosmocats.config.SecurityConfiguration;
import ua.kpi.pastushenko.cosmocats.domain.repository.CategoryRepository;
import ua.kpi.pastushenko.cosmocats.domain.repository.ProductRepository;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("no-auth")
@WebMvcTest(ProductController.class)
@Import({ApiConfiguration.class, SecurityConfiguration.class, LocalSecurityConfiguration.class, ProductService.class})
class LocalSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean ProductRepository products;
    @MockitoBean CategoryRepository categories;

    @Test void explicitlyEnabledLocalProfileAllowsAnonymousWrite() throws Exception {
        when(products.deleteById(19)).thenReturn(true);
        mvc.perform(delete("/api/products/19")).andExpect(status().isNoContent());
        verify(products).deleteById(19);
    }
}
