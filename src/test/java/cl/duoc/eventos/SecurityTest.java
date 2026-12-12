package cl.duoc.eventos;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import software.amazon.awssdk.services.s3.S3Client;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Semana 6 y 8: los endpoints exigen un JWT válido de Azure AD y además uno de los 2 roles:
 * Tickets.Descarga (solo descargar tickets) o Tickets.Admin (resto de endpoints).
 */
@SpringBootTest(properties = {"azure.tenant-id=tenant-test", "azure.client-id=client-test",
        "app.efs.path=target/efs-security-test", "management.health.rabbit.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class SecurityTest {

    @Autowired MockMvc mvc;
    @MockBean S3Client s3;
    @MockBean RabbitTemplate rabbit;

    private static JwtRequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_Tickets.Admin"));
    }

    private static JwtRequestPostProcessor descarga() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_Tickets.Descarga"));
    }

    @Test
    void sinTokenLosEndpointsResponden401() throws Exception {
        mvc.perform(post("/api/tickets").contentType(MediaType.APPLICATION_JSON).content("{\"numeroResumen\":1}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("WWW-Authenticate"));
        mvc.perform(get("/api/tickets/descargar?eventoId=1")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/tickets/1").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/tickets/1")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/tickets/s3")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/eventos/1/estadisticas")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/cola/procesar")).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenMalformadoResponde401() throws Exception {
        mvc.perform(get("/api/eventos/1/estadisticas").header("Authorization", "Bearer token-falso"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rolAdminUsaElRestoDeEndpointsPeroNoDescarga() throws Exception {
        mvc.perform(get("/api/eventos/1/estadisticas").with(admin())).andExpect(status().isOk());
        mvc.perform(get("/api/tickets/descargar?eventoId=1").with(admin())).andExpect(status().isForbidden());
        mvc.perform(get("/api/tickets/1/descargar").with(admin())).andExpect(status().isForbidden());
    }

    @Test
    void rolDescargaSoloDescargaTickets() throws Exception {
        // Pasa la autorización (404 porque no hay tickets en S3, pero no 403)
        mvc.perform(get("/api/tickets/descargar?eventoId=1").with(descarga())).andExpect(status().isNotFound());
        mvc.perform(get("/api/eventos/1/estadisticas").with(descarga())).andExpect(status().isForbidden());
        mvc.perform(post("/api/tickets").with(descarga()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"numeroResumen\":1}")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/tickets/1").with(descarga())).andExpect(status().isForbidden());
        mvc.perform(post("/api/cola/procesar").with(descarga())).andExpect(status().isForbidden());
    }

    @Test
    void tokenSinRolesResponde403() throws Exception {
        mvc.perform(get("/api/eventos/1/estadisticas").with(jwt())).andExpect(status().isForbidden());
        mvc.perform(get("/api/tickets/descargar?eventoId=1").with(jwt())).andExpect(status().isForbidden());
    }

    @Test
    void healthCheckEsPublico() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
