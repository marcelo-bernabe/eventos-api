package cl.duoc.eventos.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Estadísticas de ventas y reservas de un evento.
 * Reserva = compra registrada; venta = entradas y monto vendidos; tickets = archivos emitidos.
 */
public record EstadisticaEventoResponse(
        Long eventoId,
        String evento,
        LocalDate fecha,
        BigDecimal precioEntrada,
        long totalReservas,
        long reservasConTicket,
        long reservasSinTicket,
        long entradasVendidas,
        BigDecimal montoVendido,
        long clientesUnicos,
        long ticketsGenerados,
        long ticketsActivos,
        long ticketsEnS3,
        long ticketsSoloEfs,
        long ticketsEliminados
) {}
