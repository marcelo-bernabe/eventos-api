package cl.duoc.eventos.dto;

import cl.duoc.eventos.model.EstadoTicket;
import cl.duoc.eventos.model.Ticket;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record TicketResponse(
        Long id,
        String codigo,
        Long numeroResumen,
        Integer numeroEnCompra,
        Long eventoId,
        String evento,
        LocalDate fechaEvento,
        String usuario,
        String nombreTitular,
        String zona,
        String asiento,
        EstadoTicket estado,
        Integer versionArchivo,
        String rutaEfs,
        String keyS3,
        LocalDateTime fechaGeneracion,
        LocalDateTime fechaSubidaS3,
        LocalDateTime fechaModificacion,
        LocalDateTime fechaEliminacion
) {
    public static TicketResponse from(Ticket t) {
        return new TicketResponse(
                t.getId(),
                t.getCodigo(),
                t.getCompra().getId(),
                t.getNumeroEnCompra(),
                t.getCompra().getEvento().getId(),
                t.getCompra().getEvento().getNombre(),
                t.getCompra().getEvento().getFecha(),
                t.getUsuario(),
                t.getNombreTitular(),
                t.getZona(),
                t.getAsiento(),
                t.getEstado(),
                t.getVersionArchivo(),
                t.getRutaEfs(),
                t.getKeyS3(),
                t.getFechaGeneracion(),
                t.getFechaSubidaS3(),
                t.getFechaModificacion(),
                t.getFechaEliminacion());
    }
}
