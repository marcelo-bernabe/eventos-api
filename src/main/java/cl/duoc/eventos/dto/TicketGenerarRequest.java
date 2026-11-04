package cl.duoc.eventos.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Genera un ticket por cada entrada de la compra (reserva) indicada. */
public record TicketGenerarRequest(
        @NotNull(message = "El numeroResumen (compra) es obligatorio") Long numeroResumen,
        @Size(max = 50, message = "La zona admite hasta 50 caracteres") String zona
) {}
