package cl.duoc.eventos.dto;

import cl.duoc.eventos.model.Compra;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Resumen de compra devuelto por la API (requisito semana 1). */
public record ResumenCompraResponse(
        Long numeroResumen,
        Long eventoId,
        String evento,
        LocalDate fechaEvento,
        String nombreCliente,
        String emailCliente,
        Integer numeroEntradas,
        BigDecimal precioUnitario,
        BigDecimal precioTotal,
        LocalDateTime fechaCompra
) {
    public static ResumenCompraResponse from(Compra c) {
        return new ResumenCompraResponse(
                c.getId(),
                c.getEvento().getId(),
                c.getEvento().getNombre(),
                c.getEvento().getFecha(),
                c.getNombreCliente(),
                c.getEmailCliente(),
                c.getCantidad(),
                c.getPrecioUnitario(),
                c.getPrecioTotal(),
                c.getFechaCompra());
    }
}
