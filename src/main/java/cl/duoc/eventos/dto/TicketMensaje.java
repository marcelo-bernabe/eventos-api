package cl.duoc.eventos.dto;

import cl.duoc.eventos.model.Ticket;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Mensaje que viaja por la cola 1 con los datos de una operación sobre un ticket. */
public record TicketMensaje(
        String operacion,
        Long ticketId,
        String codigo,
        Long numeroResumen,
        Long eventoId,
        String evento,
        LocalDate fechaEvento,
        String usuario,
        String nombreTitular,
        String zona,
        String asiento,
        BigDecimal precio,
        String estado,
        Integer versionArchivo,
        String keyS3,
        Instant fechaMensaje
) {
    public static TicketMensaje from(Ticket t, String operacion) {
        return new TicketMensaje(
                operacion,
                t.getId(),
                t.getCodigo(),
                t.getCompra().getId(),
                t.getCompra().getEvento().getId(),
                t.getCompra().getEvento().getNombre(),
                t.getCompra().getEvento().getFecha(),
                t.getUsuario(),
                t.getNombreTitular(),
                t.getZona(),
                t.getAsiento(),
                t.getCompra().getPrecioUnitario(),
                t.getEstado().name(),
                t.getVersionArchivo(),
                t.getKeyS3(),
                Instant.now());
    }
}
