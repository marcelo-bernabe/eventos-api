package cl.duoc.eventos.service;

import cl.duoc.eventos.dto.TicketMensaje;
import cl.duoc.eventos.model.TicketRegistro;
import cl.duoc.eventos.repository.TicketRegistroRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Consumidor (semana 8): lee los mensajes de la cola 1 y los guarda en la tabla TICKET_REGISTRO_COLA.
 * Los mensajes que no se pueden leer, validar o guardar se envían a la cola 2 con el motivo del error.
 */
@Service
public class ColaService {

    private static final Set<String> OPERACIONES = Set.of("GENERADO", "SUBIDO_S3", "MODIFICADO", "ELIMINADO");

    private final RabbitTemplate rabbit;
    private final AmqpAdmin admin;
    private final ObjectMapper mapper;
    private final TicketRegistroRepository repo;
    private final TicketColaProducer producer;
    private final String cola1;
    private final String cola2;

    public ColaService(RabbitTemplate rabbit, AmqpAdmin admin, ObjectMapper mapper, TicketRegistroRepository repo,
                       TicketColaProducer producer,
                       @Value("${app.cola.cola1}") String cola1, @Value("${app.cola.cola2}") String cola2) {
        this.rabbit = rabbit;
        this.admin = admin;
        this.mapper = mapper;
        this.repo = repo;
        this.producer = producer;
        this.cola1 = cola1;
        this.cola2 = cola2;
    }

    public record ResultadoProcesamiento(int leidos, int guardados, int enviadosACola2, List<String> errores,
                                         Map<String, Object> estadoColas) {}

    /** Consume hasta {@code max} mensajes de la cola 1. */
    public ResultadoProcesamiento procesar(int max) {
        int leidos = 0, guardados = 0, fallidos = 0;
        List<String> errores = new ArrayList<>();
        while (leidos < max) {
            Message msg = rabbit.receive(cola1);
            if (msg == null) break;
            leidos++;
            String cuerpo = new String(msg.getBody(), StandardCharsets.UTF_8);
            try {
                TicketMensaje m = mapper.readValue(cuerpo, TicketMensaje.class);
                validar(m);
                repo.save(registro(m));
                guardados++;
            } catch (Exception e) {
                fallidos++;
                String motivo = motivo(e);
                errores.add(motivo);
                producer.enviarError("CONSUMIDOR", motivo, cuerpo);
            }
        }
        return new ResultadoProcesamiento(leidos, guardados, fallidos, errores, estado());
    }

    /** Muestra los mensajes de la cola 2 sin quitarlos (se leen y se vuelven a encolar). */
    public List<JsonNode> errores(int max) {
        List<Message> leidos = new ArrayList<>();
        while (leidos.size() < max) {
            Message m = rabbit.receive(cola2);
            if (m == null) break;
            leidos.add(m);
        }
        List<JsonNode> resultado = new ArrayList<>();
        for (Message m : leidos) {
            String cuerpo = new String(m.getBody(), StandardCharsets.UTF_8);
            try {
                resultado.add(mapper.readTree(cuerpo));
            } catch (Exception e) {
                resultado.add(mapper.getNodeFactory().textNode(cuerpo));
            }
            rabbit.send(cola2, TicketColaProducer.mensaje(cuerpo)); // vuelve a la cola 2 (exchange por defecto)
        }
        return resultado;
    }

    public List<TicketRegistro> registros() {
        return repo.findAll(Sort.by(Sort.Direction.DESC, "id"));
    }

    /** Cantidad de mensajes pendientes y consumidores de cada cola. */
    public Map<String, Object> estado() {
        Map<String, Object> estado = new LinkedHashMap<>();
        estado.put("cola1", info(cola1));
        estado.put("cola2", info(cola2));
        return estado;
    }

    private Map<String, Object> info(String cola) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nombre", cola);
        QueueInformation qi = admin.getQueueInfo(cola);
        m.put("mensajes", qi == null ? 0 : qi.getMessageCount());
        m.put("consumidores", qi == null ? 0 : qi.getConsumerCount());
        return m;
    }

    private void validar(TicketMensaje m) {
        List<String> problemas = new ArrayList<>();
        if (m.operacion() == null || !OPERACIONES.contains(m.operacion())) problemas.add("operacion inválida: " + m.operacion());
        if (m.ticketId() == null || m.ticketId() <= 0) problemas.add("ticketId obligatorio");
        if (m.codigo() == null || m.codigo().isBlank() || m.codigo().length() > 20) problemas.add("codigo obligatorio (máx. 20)");
        if (m.eventoId() == null) problemas.add("eventoId obligatorio");
        if (m.nombreTitular() == null || m.nombreTitular().isBlank()) problemas.add("nombreTitular obligatorio");
        if (m.precio() != null && m.precio().compareTo(BigDecimal.ZERO) < 0) problemas.add("precio negativo");
        if (!problemas.isEmpty()) {
            throw new IllegalArgumentException("Mensaje inválido: " + String.join("; ", problemas));
        }
    }

    private TicketRegistro registro(TicketMensaje m) {
        TicketRegistro r = new TicketRegistro();
        r.setOperacion(m.operacion());
        r.setTicketId(m.ticketId());
        r.setCodigo(m.codigo());
        r.setNumeroResumen(m.numeroResumen());
        r.setEventoId(m.eventoId());
        r.setEvento(m.evento());
        r.setFechaEvento(m.fechaEvento());
        r.setUsuario(m.usuario());
        r.setNombreTitular(m.nombreTitular());
        r.setZona(m.zona());
        r.setAsiento(m.asiento());
        r.setPrecio(m.precio());
        r.setEstadoTicket(m.estado());
        r.setVersionArchivo(m.versionArchivo());
        r.setKeyS3(m.keyS3());
        r.setFechaMensaje(m.fechaMensaje());
        r.setFechaProcesado(LocalDateTime.now());
        return r;
    }

    private static String motivo(Exception e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        String detalle = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
        return detalle.length() > 300 ? detalle.substring(0, 300) : detalle;
    }
}
