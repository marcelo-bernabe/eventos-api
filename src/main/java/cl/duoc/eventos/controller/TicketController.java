package cl.duoc.eventos.controller;

import cl.duoc.eventos.dto.ArchivoEfsResponse;
import cl.duoc.eventos.dto.ArchivoS3Response;
import cl.duoc.eventos.dto.TicketGenerarRequest;
import cl.duoc.eventos.dto.TicketResponse;
import cl.duoc.eventos.dto.TicketUpdateRequest;
import cl.duoc.eventos.model.EstadoTicket;
import cl.duoc.eventos.model.Ticket;
import cl.duoc.eventos.service.TicketPdfService;
import cl.duoc.eventos.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Semana 3: tickets personalizados generados en EFS y almacenados en S3 por evento y usuario.
 */
@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService service;

    public TicketController(TicketService service) {
        this.service = service;
    }

    /** Genera un ticket por entrada de la reserva en EFS y (por defecto) lo sube automáticamente a S3. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public List<TicketResponse> generar(@Valid @RequestBody TicketGenerarRequest req,
                                        @RequestParam(required = false) Boolean subirS3) {
        return map(service.generar(req, subirS3));
    }

    /** Historial de tickets generados (incluye eliminados) con filtros opcionales. */
    @GetMapping("/historial")
    public List<TicketResponse> historial(
            @RequestParam(required = false) Long eventoId,
            @RequestParam(required = false) String usuario,
            @RequestParam(required = false) EstadoTicket estado,
            @RequestParam(required = false) Long numeroResumen,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return map(service.historial(eventoId, usuario, estado, numeroResumen, desde, hasta));
    }

    @GetMapping("/{id}")
    public TicketResponse obtener(@PathVariable Long id) {
        return TicketResponse.from(service.obtener(id));
    }

    /** Modifica los detalles del ticket: regenera el PDF en EFS y lo reemplaza en S3. */
    @PutMapping("/{id}")
    public TicketResponse modificar(@PathVariable Long id, @Valid @RequestBody TicketUpdateRequest req) {
        return TicketResponse.from(service.modificar(id, req));
    }

    /** Elimina el ticket de S3 y EFS (el registro queda en el historial como ELIMINADO). */
    @DeleteMapping("/{id}")
    public Map<String, Object> eliminar(@PathVariable Long id) {
        Ticket t = service.eliminar(id);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("mensaje", "Ticket " + id + " eliminado de S3 y EFS");
        r.put("ticket", TicketResponse.from(t));
        return r;
    }

    /** Sube a S3 un ticket que está solo en EFS. */
    @PostMapping("/{id}/s3")
    @ResponseStatus(HttpStatus.CREATED)
    public ArchivoS3Response subir(@PathVariable Long id) {
        return service.subir(id);
    }

    /** Sube a S3 todos los tickets pendientes (estado GENERADO) de un evento y/o usuario. */
    @PostMapping("/s3")
    public List<TicketResponse> subirPendientes(@RequestParam(required = false) Long eventoId,
                                                @RequestParam(required = false) String usuario) {
        return map(service.subirPendientes(eventoId, usuario));
    }

    /** Descarga un ticket desde S3. */
    @GetMapping("/{id}/descargar")
    public ResponseEntity<byte[]> descargar(@PathVariable Long id) {
        Ticket t = service.obtener(id);
        return archivo(service.descargar(id), TicketPdfService.nombreArchivo(t), MediaType.APPLICATION_PDF);
    }

    /** Descarga en ZIP los tickets de un evento y/o usuario desde S3. */
    @GetMapping("/descargar")
    public ResponseEntity<byte[]> descargarZip(@RequestParam(required = false) Long eventoId,
                                               @RequestParam(required = false) String usuario) {
        String nombre = "tickets"
                + (eventoId != null ? "-evento" + eventoId : "")
                + (usuario != null && !usuario.isBlank() ? "-" + TicketService.usuario(usuario) : "")
                + ".zip";
        return archivo(service.descargarZip(eventoId, usuario), nombre, MediaType.parseMediaType("application/zip"));
    }

    /** Objetos de tickets presentes en el bucket S3. */
    @GetMapping("/s3")
    public List<ArchivoS3Response> listarS3(@RequestParam(required = false) Long eventoId,
                                            @RequestParam(required = false) String usuario) {
        return service.listarS3(eventoId, usuario);
    }

    /** Archivos de tickets presentes en el almacenamiento temporal EFS. */
    @GetMapping("/efs")
    public List<ArchivoEfsResponse> listarEfs(@RequestParam(required = false) Long eventoId,
                                              @RequestParam(required = false) String usuario) {
        return service.listarEfs(eventoId, usuario);
    }

    /** Limpia el almacenamiento temporal: borra de EFS los tickets ya respaldados en S3. */
    @DeleteMapping("/efs")
    public Map<String, Object> limpiarEfs() {
        return Map.of("mensaje", "Temporales de EFS ya respaldados en S3 eliminados", "archivosEliminados", service.limpiarEfs());
    }

    private List<TicketResponse> map(List<Ticket> tickets) {
        return tickets.stream().map(TicketResponse::from).toList();
    }

    private ResponseEntity<byte[]> archivo(byte[] bytes, String nombre, MediaType tipo) {
        return ResponseEntity.ok()
                .contentType(tipo)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(nombre).build().toString())
                .body(bytes);
    }
}
