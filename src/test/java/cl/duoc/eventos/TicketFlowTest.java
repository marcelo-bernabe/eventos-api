package cl.duoc.eventos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import software.amazon.awssdk.services.s3.model.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Flujo completo de tickets: EFS real (carpeta temporal) + bucket S3 simulado en memoria.
 */
@SpringBootTest(properties = {"azure.tenant-id=tenant-test", "azure.client-id=client-test",
        "management.health.rabbit.enabled=false"})
@ActiveProfiles("local")
class TicketFlowTest {

    private static final Path EFS;

    static {
        try {
            EFS = Files.createTempDirectory("efs-test");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("app.efs.path", EFS::toString);
    }

    @Autowired WebApplicationContext ctx;
    @Autowired ObjectMapper json;
    @MockBean S3Client s3;
    @MockBean RabbitTemplate rabbit;

    private MockMvc mvc;
    private final Map<String, byte[]> bucket = new ConcurrentHashMap<>();

    @BeforeEach
    void s3EnMemoria() {
        // Todas las peticiones del flujo van con un JWT válido (la seguridad se prueba en SecurityTest)
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity())
                .defaultRequest(get("/").with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_Tickets.Admin"),
                        new SimpleGrantedAuthority("ROLE_Tickets.Descarga")))).build();
        when(s3.putObject(any(PutObjectRequest.class), any(RequestBody.class))).thenAnswer(inv -> {
            PutObjectRequest r = inv.getArgument(0);
            RequestBody b = inv.getArgument(1);
            try (InputStream in = b.contentStreamProvider().newStream()) {
                bucket.put(r.key(), in.readAllBytes());
            }
            return PutObjectResponse.builder().build();
        });
        when(s3.headObject(any(HeadObjectRequest.class))).thenAnswer(inv -> {
            byte[] v = bucket.get(((HeadObjectRequest) inv.getArgument(0)).key());
            if (v == null) throw NoSuchKeyException.builder().statusCode(404).build();
            return HeadObjectResponse.builder().contentLength((long) v.length).lastModified(Instant.now()).build();
        });
        when(s3.getObjectAsBytes(any(GetObjectRequest.class))).thenAnswer(inv ->
                ResponseBytes.fromByteArray(GetObjectResponse.builder().build(),
                        bucket.get(((GetObjectRequest) inv.getArgument(0)).key())));
        when(s3.deleteObject(any(DeleteObjectRequest.class))).thenAnswer(inv -> {
            bucket.remove(((DeleteObjectRequest) inv.getArgument(0)).key());
            return DeleteObjectResponse.builder().build();
        });
        when(s3.listObjectsV2(any(ListObjectsV2Request.class))).thenAnswer(inv -> {
            String prefijo = ((ListObjectsV2Request) inv.getArgument(0)).prefix();
            List<S3Object> objetos = new ArrayList<>();
            bucket.forEach((k, v) -> {
                if (prefijo == null || k.startsWith(prefijo)) {
                    objetos.add(S3Object.builder().key(k).size((long) v.length).lastModified(Instant.now()).build());
                }
            });
            return ListObjectsV2Response.builder().contents(objetos).isTruncated(false).build();
        });
    }

    @Test
    void cicloDeVidaCompletoDeLosTickets() throws Exception {
        // Reserva de 2 entradas para el evento 1
        long reserva = leer(mvc.perform(post("/api/compras").contentType(MediaType.APPLICATION_JSON).content("""
                {"eventoId": 1, "nombreCliente": "José Núñez", "emailCliente": "jose.nunez@mail.com", "cantidad": 2}
                """)).andExpect(status().isCreated())).get("numeroResumen").asLong();

        // Generar: 2 PDFs en EFS y subida automática a S3 en evento1/{usuario}/ticketNNN.pdf
        JsonNode tickets = leer(mvc.perform(post("/api/tickets").contentType(MediaType.APPLICATION_JSON)
                .content("{\"numeroResumen\": " + reserva + ", \"zona\": \"VIP\"}")).andExpect(status().isCreated()));
        assertEquals(2, tickets.size());
        long id = tickets.get(0).get("id").asLong();
        String key = tickets.get(0).get("keyS3").asText();
        assertEquals(String.format("evento1/jose.nunez_mail.com/ticket%03d.pdf", id), key);
        assertEquals("SUBIDO_S3", tickets.get(0).get("estado").asText());
        assertTrue(Files.isRegularFile(EFS.resolve(key)), "el ticket debe existir en EFS");
        assertTrue(bucket.containsKey(key), "el ticket debe existir en S3");

        // No se pueden generar dos veces para la misma reserva
        mvc.perform(post("/api/tickets").contentType(MediaType.APPLICATION_JSON)
                .content("{\"numeroResumen\": " + reserva + "}")).andExpect(status().isConflict());

        // Modificar: regenera en EFS y reemplaza en S3
        byte[] antes = bucket.get(key);
        JsonNode mod = leer(mvc.perform(put("/api/tickets/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombreTitular\": \"María Soto\", \"asiento\": \"F-12\"}")).andExpect(status().isOk()));
        assertEquals(2, mod.get("versionArchivo").asInt());
        assertEquals("VIP", mod.get("zona").asText());
        assertFalse(java.util.Arrays.equals(antes, bucket.get(key)), "S3 debe tener la nueva versión");

        // Descargar uno y ZIP por evento / usuario
        byte[] pdf = mvc.perform(get("/api/tickets/" + id + "/descargar")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertEquals("%PDF", new String(pdf, 0, 4));
        assertEquals(2, entradasZip(mvc.perform(get("/api/tickets/descargar?eventoId=1")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray()));
        assertEquals(2, entradasZip(mvc.perform(get("/api/tickets/descargar?usuario=jose.nunez@mail.com"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()));

        // Eliminar un ticket específico (S3 + EFS); queda en el historial
        mvc.perform(delete("/api/tickets/" + id)).andExpect(status().isOk());
        assertFalse(bucket.containsKey(key));
        assertFalse(Files.exists(EFS.resolve(key)));
        mvc.perform(delete("/api/tickets/" + id)).andExpect(status().isNotFound());
        assertEquals(1, leer(mvc.perform(get("/api/tickets/historial?eventoId=1&estado=ELIMINADO"))).size());
        assertEquals(2, leer(mvc.perform(get("/api/tickets/historial?numeroResumen=" + reserva))).size());

        // Generación sin subida automática + subida manual
        long reserva2 = leer(mvc.perform(post("/api/compras").contentType(MediaType.APPLICATION_JSON).content("""
                {"eventoId": 1, "nombreCliente": "Ana Rojas", "emailCliente": "ana@mail.com", "cantidad": 1}
                """))).get("numeroResumen").asLong();
        JsonNode t2 = leer(mvc.perform(post("/api/tickets?subirS3=false").contentType(MediaType.APPLICATION_JSON)
                .content("{\"numeroResumen\": " + reserva2 + "}"))).get(0);
        assertEquals("GENERADO", t2.get("estado").asText());
        mvc.perform(get("/api/tickets/" + t2.get("id").asLong() + "/descargar")).andExpect(status().isNotFound());
        mvc.perform(post("/api/tickets/" + t2.get("id").asLong() + "/s3")).andExpect(status().isCreated());
        mvc.perform(post("/api/tickets/" + t2.get("id").asLong() + "/s3")).andExpect(status().isConflict());

        // Estadísticas del evento 1
        JsonNode est = leer(mvc.perform(get("/api/eventos/1/estadisticas")).andExpect(status().isOk()));
        assertEquals(2, est.get("totalReservas").asLong());
        assertEquals(3, est.get("entradasVendidas").asLong());
        assertEquals(2, est.get("ticketsEnS3").asLong());
        assertEquals(1, est.get("ticketsEliminados").asLong());

        // Limpieza del almacenamiento temporal: EFS vacío, S3 intacto
        assertEquals(2, leer(mvc.perform(delete("/api/tickets/efs"))).get("archivosEliminados").asInt());
        assertEquals(0, leer(mvc.perform(get("/api/tickets/efs"))).size());
        assertEquals(2, leer(mvc.perform(get("/api/tickets/s3?eventoId=1"))).size());

        // Semana 8: cada operación sobre los tickets se publicó en la cola 1
        // (3 generados + 1 modificado + 1 eliminado + 1 subido manualmente)
        verify(rabbit, times(6)).send(eq("tickets.exchange"), eq("ticket"), any(Message.class));
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsByteArray());
    }

    private int entradasZip(byte[] zip) throws IOException {
        int n = 0;
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                assertTrue(e.getName().startsWith("evento1/"));
                n++;
            }
        }
        return n;
    }
}
