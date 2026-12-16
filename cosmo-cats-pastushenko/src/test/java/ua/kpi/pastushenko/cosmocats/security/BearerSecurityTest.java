package ua.kpi.pastushenko.cosmocats.security;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ua.kpi.pastushenko.cosmocats.api.controller.ProductController;
import ua.kpi.pastushenko.cosmocats.application.service.ProductService;
import ua.kpi.pastushenko.cosmocats.config.ApiConfiguration;
import ua.kpi.pastushenko.cosmocats.config.SecurityConfiguration;
import ua.kpi.pastushenko.cosmocats.domain.model.ProductPage;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = ProductController.class, properties = "cosmo.api-key=")
@Import({ApiConfiguration.class, SecurityConfiguration.class})
class BearerSecurityTest {
    private static final TestJwtIssuer ISSUER = new TestJwtIssuer();
    private static final String PRODUCTS = "/api/products";
    @Autowired MockMvc mvc;
    @MockitoBean ProductService products;
    @DynamicPropertySource static void jwtSettings(DynamicPropertyRegistry registry) { ISSUER.configure(registry); }
    @AfterAll static void closeIssuer() { ISSUER.close(); }

    @ParameterizedTest
    @ValueSource(strings = {"/api/products", "/api/categories", "/api/orders"})
    void anonymousRequestGetsBearerChallenge(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", startsWith("Bearer")));
        verifyNoInteractions(products);
    }

    @Test void noConfiguredKeyDoesNotGrantAccess() throws Exception {
        mvc.perform(get(PRODUCTS).header("X-API-Key", "anything")).andExpect(status().isUnauthorized());
        verifyNoInteractions(products);
    }

    @Test void unrecognizedScopeCannotRead() throws Exception {
        mvc.perform(get(PRODUCTS).header("Authorization", "Bearer " + ISSUER.token("unrelated")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(products);
    }

    @Test void signedReadTokenCanListButCannotDelete() throws Exception {
        String bearer = "Bearer " + ISSUER.token("market.read");
        when(products.findPage(0, 20)).thenReturn(new ProductPage(List.of(), 0, 20, 0));
        mvc.perform(get(PRODUCTS).header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0)).andExpect(cookie().doesNotExist("JSESSIONID"));
        mvc.perform(delete(PRODUCTS + "/1").header("Authorization", bearer)).andExpect(status().isForbidden());
        verify(products, never()).delete(anyLong());
        mvc.perform(get(PRODUCTS)).andExpect(status().isUnauthorized());
    }

    @Test void signedWriteTokenCanDelete() throws Exception {
        mvc.perform(delete(PRODUCTS + "/1").header("Authorization", "Bearer " + ISSUER.token("market.write")))
                .andExpect(status().isNoContent());
        verify(products).delete(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"issuer", "audience", "expired", "no-expiry", "malformed"})
    void rejectsInvalidAccessToken(String problem) throws Exception {
        String token = switch (problem) {
            case "issuer" -> ISSUER.token("market.read", ISSUER.uri() + "/other", "cosmo-api", Instant.now().plusSeconds(300));
            case "audience" -> ISSUER.token("market.read", ISSUER.uri(), "other-api", Instant.now().plusSeconds(300));
            case "no-expiry" -> ISSUER.token("market.read", ISSUER.uri(), "cosmo-api", null);
            case "expired" -> ISSUER.token("market.read", ISSUER.uri(), "cosmo-api", Instant.now().minusSeconds(300));
            default -> "not-a-jwt";
        };
        mvc.perform(get(PRODUCTS).header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        verifyNoInteractions(products);
    }

    @Test void tokenSignedByAnUntrustedKeyIsRejected() throws Exception {
        try (var other = new TestJwtIssuer()) {
            String token = other.token("market.read", ISSUER.uri(), "cosmo-api", Instant.now().plusSeconds(300));
            mvc.perform(get(PRODUCTS).header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
            verifyNoInteractions(products);
        }
    }
}
