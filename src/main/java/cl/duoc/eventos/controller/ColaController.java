package cl.duoc.eventos.controller;

import cl.duoc.eventos.model.TicketRegistro;
import cl.duoc.eventos.service.ColaService;
import cl.duoc.eventos.service.TicketColaProducer;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Semana 8: gestión de las colas de RabbitMQ.
 * POST /api/cola/procesar es el endpoint adicional que consume la cola 1 y guarda en la base de datos.
 */
@RestController
@RequestMapping("/api/cola")
public class ColaController {

    private final ColaService service;
    private final TicketColaProducer producer;

    public ColaController(ColaService service, TicketColaProducer producer) {
        this.service = service;
        this.producer = producer;
    }

    /** Mensajes pendientes en la cola 1 y en la cola 2 (errores). */
    @GetMapping("/estado")
    public Map<String, Object> estado() {
        return service.estado();
    }

    /** Consume los mensajes de la cola 1: los válidos se guardan en TICKET_REGISTRO_COLA y los que fallan van a la cola 2. */
    @PostMapping("/procesar")
    public ColaService.ResultadoProcesamiento procesar(@RequestParam(defaultValue = "100") int max) {
        return service.procesar(Math.max(1, Math.min(max, 1000)));
    }

    /** Registros guardados en la base de datos a partir de la cola 1. */
    @GetMapping("/registros")
    public List<TicketRegistro> registros() {
        return service.registros();
    }

    /** Mensajes con error almacenados en la cola 2 (se muestran sin quitarlos de la cola). */
    @GetMapping("/errores")
    public List<JsonNode> errores(@RequestParam(defaultValue = "50") int max) {
        return service.errores(Math.max(1, Math.min(max, 500)));
    }

    /** Publica un mensaje manual en la cola 1 (útil para probar el manejo de mensajes con error). */
    @PostMapping("/mensajes")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> publicar(@RequestBody JsonNode mensaje) {
        boolean enCola1 = producer.publicarJson(mensaje.toString());
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("mensaje", enCola1 ? "Mensaje publicado en la cola 1" : "No se pudo publicar en la cola 1: enviado a la cola 2");
        r.put("estadoColas", service.estado());
        return r;
    }
}
