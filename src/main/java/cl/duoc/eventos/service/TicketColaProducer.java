package cl.duoc.eventos.service;

import cl.duoc.eventos.config.RabbitConfig;
import cl.duoc.eventos.dto.MensajeError;
import cl.duoc.eventos.dto.TicketMensaje;
import cl.duoc.eventos.model.Ticket;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

/**
 * Productor (semana 8): publica en la cola 1 los datos de cada operación sobre un ticket.
 * Si la publicación falla, el ticket se envía a la cola 2 (mensajes con errores).
 * Nunca interrumpe la operación del ticket: un problema con RabbitMQ solo queda registrado.
 */
@Service
public class TicketColaProducer {

    private static final Logger log = LoggerFactory.getLogger(TicketColaProducer.class);

    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;
    private final String exchange;

    public TicketColaProducer(RabbitTemplate rabbit, ObjectMapper mapper, @Value("${app.cola.exchange}") String exchange) {
        this.rabbit = rabbit;
        this.mapper = mapper;
        this.exchange = exchange;
    }

    public void publicar(Ticket t, String operacion) {
        try {
            publicarJson(mapper.writeValueAsString(TicketMensaje.from(t, operacion)));
        } catch (Exception e) {
            enviarError("PRODUCTOR", "No se pudo serializar el ticket " + t.getId() + ": " + e.getMessage(), String.valueOf(t.getId()));
        }
    }

    /** Publica un JSON en la cola 1; si falla, lo deriva a la cola 2. Devuelve true si llegó a la cola 1. */
    public boolean publicarJson(String json) {
        try {
            rabbit.send(exchange, RabbitConfig.RK_TICKET, mensaje(json));
            return true;
        } catch (AmqpException e) {
            log.warn("No se pudo publicar en la cola 1: {}", e.getMessage());
            enviarError("PRODUCTOR", "No se pudo publicar en la cola 1: " + e.getMessage(), json);
            return false;
        }
    }

    /** Envía a la cola 2 el contenido original junto con el motivo del error. */
    public void enviarError(String origen, String motivo, String contenidoOriginal) {
        try {
            String json = mapper.writeValueAsString(new MensajeError(origen, motivo, contenidoOriginal, Instant.now()));
            rabbit.send(exchange, RabbitConfig.RK_ERROR, mensaje(json));
        } catch (Exception e) {
            log.error("No se pudo enviar el mensaje a la cola 2 ({}): {}", motivo, e.getMessage());
        }
    }

    static Message mensaje(String json) {
        return MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding(StandardCharsets.UTF_8.name())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
    }
}
