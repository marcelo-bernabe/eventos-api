package cl.duoc.eventos;

import cl.duoc.eventos.repository.TicketRegistroRepository;
import cl.duoc.eventos.service.ColaService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import software.amazon.awssdk.services.s3.S3Client;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Semana 8: el consumidor guarda en la tabla TICKET_REGISTRO_COLA los mensajes válidos de la cola 1
 * y envía a la cola 2 los que no se pueden leer o validar.
 */
@SpringBootTest(properties = {"azure.tenant-id=tenant-test", "azure.client-id=client-test",
        "app.efs.path=target/efs-cola-test", "management.health.rabbit.enabled=false"})
@ActiveProfiles("local")
class ColaServiceTest {

    @Autowired ColaService service;
    @Autowired TicketRegistroRepository registros;
    @MockBean RabbitTemplate rabbit;
    @MockBean AmqpAdmin admin;
    @MockBean S3Client s3;

    private static Message msg(String json) {
        return new Message(json.getBytes(StandardCharsets.UTF_8), new MessageProperties());
    }

    @Test
    void guardaLosValidosYEnviaLosErroresALaCola2() {
        String valido = """
                {"operacion":"GENERADO","ticketId":10,"codigo":"ABC123","numeroResumen":5,"eventoId":1,
                 "evento":"Concierto","fechaEvento":"2026-12-24","usuario":"ana_mail.com","nombreTitular":"Ana",
                 "zona":"VIP","precio":25000,"estado":"SUBIDO_S3","versionArchivo":1,
                 "keyS3":"evento1/ana_mail.com/ticket010.pdf","fechaMensaje":"2026-12-08T10:00:00Z"}""";
        String sinTitular = """
                {"operacion":"GENERADO","ticketId":11,"codigo":"XYZ","eventoId":1}""";
        String noEsJson = "esto no es un ticket";
        when(rabbit.receive("tickets.cola1")).thenReturn(msg(valido), msg(sinTitular), msg(noEsJson), null);
        when(admin.getQueueInfo(anyString())).thenAnswer(inv -> new QueueInformation(inv.getArgument(0), 0, 0));
        long antes = registros.count();

        ColaService.ResultadoProcesamiento r = service.procesar(100);

        assertEquals(3, r.leidos());
        assertEquals(1, r.guardados());
        assertEquals(2, r.enviadosACola2());
        assertEquals(antes + 1, registros.count());
        assertEquals("ABC123", registros.findAll().get(registros.findAll().size() - 1).getCodigo());

        ArgumentCaptor<Message> errores = ArgumentCaptor.forClass(Message.class);
        verify(rabbit, times(2)).send(eq("tickets.exchange"), eq("error"), errores.capture());
        List<String> cuerpos = errores.getAllValues().stream()
                .map(m -> new String(m.getBody(), StandardCharsets.UTF_8)).toList();
        assertTrue(cuerpos.get(0).contains("nombreTitular obligatorio"), cuerpos.get(0));
        assertTrue(cuerpos.get(1).contains("esto no es un ticket"), cuerpos.get(1));
    }
}
