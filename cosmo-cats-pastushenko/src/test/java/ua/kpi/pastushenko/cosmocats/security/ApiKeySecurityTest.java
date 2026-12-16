package ua.kpi.pastushenko.cosmocats.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ua.kpi.pastushenko.cosmocats.api.controller.ProductController;
import ua.kpi.pastushenko.cosmocats.application.service.ProductService;
import ua.kpi.pastushenko.cosmocats.config.ApiConfiguration;
import ua.kpi.pastushenko.cosmocats.config.SecurityConfiguration;
import ua.kpi.pastushenko.cosmocats.domain.model.ProductPage;
import ua.kpi.pastushenko.cosmocats.domain.repository.CategoryRepository;
import ua.kpi.pastushenko.cosmocats.domain.repository.ProductRepository;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = ProductController.class, properties = "cosmo.api-key=fixture-reader")
@Import({ApiConfiguration.class, SecurityConfiguration.class, ProductService.class})
class ApiKeySecurityTest {
    private static final String API = "/api/products";
    private static final String KEY = "X-API-Key";
    private static final String READER = "fixture-reader";
    @Autowired MockMvc mvc;
    @Autowired ProductService service;
    @MockitoBean ProductRepository products;
    @MockitoBean CategoryRepository categories;

    @Test void keyReadsButCannotWriteAndIsNotRemembered() throws Exception {
        when(products.findPage(any())).thenReturn(new ProductPage(List.of(), 0, 20, 0));
        mvc.perform(get(API).header(KEY, READER)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(delete(API + "/1").header(KEY, READER)).andExpect(status().isForbidden());
        mvc.perform(get(API)).andExpect(status().isUnauthorized());
        verify(products, never()).deleteById(anyLong());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "wrong", "fixture-reader-extra"})
    void rejectsInvalidKeys(String key) throws Exception {
        mvc.perform(get(API).header(KEY, key)).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "ApiKey"));
        verifyNoInteractions(products);
    }

    @Test void rejectsAmbiguousCredentials() throws Exception {
        mvc.perform(get(API).header(KEY, READER, READER)).andExpect(status().isBadRequest());
        mvc.perform(get(API).header(KEY, READER).header("Authorization", "Bearer invalid"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(products);
    }

    @Test @WithMockUser(roles = "READER")
    void directServiceCallAlsoRequiresEditor() {
        assertThatThrownBy(() -> service.delete(42L)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(products);
    }

    @Test @WithMockUser(roles = "EDITOR")
    void editorCanCallWriteMethod() {
        when(products.deleteById(42L)).thenReturn(true);
        service.delete(42L);
        verify(products).deleteById(42L);
    }
}
