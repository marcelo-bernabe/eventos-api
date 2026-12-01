package cl.duoc.eventos;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import software.amazon.awssdk.services.s3.S3Client;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Semana 6: los endpoints exigen un JWT válido; sin token responden 401. El health check es público.
 */
@SpringBootTest(properties = {"azure.tenant-id=tenant-test", "azure.client-id=client-test", "app.efs.path=target/efs-security-test"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class SecurityTest {

    @Autowired MockMvc mvc;
    @MockBean S3Client s3;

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
    }

    @Test
    void tokenMalformadoResponde401() throws Exception {
        mvc.perform(get("/api/eventos/1/estadisticas").header("Authorization", "Bearer token-falso"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void conTokenValidoSeAccede() throws Exception {
        mvc.perform(get("/api/eventos/1/estadisticas").with(jwt())).andExpect(status().isOk());
    }

    @Test
    void healthCheckEsPublico() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
