package cl.duoc.eventos.controller;

import cl.duoc.eventos.dto.EstadisticaEventoResponse;
import cl.duoc.eventos.dto.EventoRequest;
import cl.duoc.eventos.model.Evento;
import cl.duoc.eventos.service.EstadisticaService;
import cl.duoc.eventos.service.EventoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/eventos")
public class EventoController {

    private final EventoService service;
    private final EstadisticaService estadisticaService;

    public EventoController(EventoService service, EstadisticaService estadisticaService) {
        this.service = service;
        this.estadisticaService = estadisticaService;
    }

    /** Semana 3: estadísticas de ventas y reservas de todos los eventos. */
    @GetMapping("/estadisticas")
    public List<EstadisticaEventoResponse> estadisticas() {
        return estadisticaService.todos();
    }

    /** Semana 3: estadísticas de ventas y reservas de un evento. */
    @GetMapping("/{id}/estadisticas")
    public EstadisticaEventoResponse estadisticasEvento(@PathVariable Long id) {
        return estadisticaService.deEvento(id);
    }

    /** S1: lista de eventos disponibles (nombre, fecha, precio). */
    @GetMapping
    public List<Evento> listar() {
        return service.listar();
    }

    @GetMapping("/{id}")
    public Evento obtener(@PathVariable Long id) {
        return service.obtener(id);
    }

    /** S1: agregar un nuevo evento (persistido en Oracle Cloud). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Evento crear(@Valid @RequestBody EventoRequest req) {
        return service.crear(req);
    }
}
