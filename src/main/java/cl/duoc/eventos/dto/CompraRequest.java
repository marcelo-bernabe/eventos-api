package cl.duoc.eventos.dto;

import jakarta.validation.constraints.*;

public record CompraRequest(
        @NotNull(message = "El eventoId es obligatorio") Long eventoId,
        @NotBlank(message = "El nombre del cliente es obligatorio") String nombreCliente,
        @Email(message = "Email inválido") String emailCliente,
        @NotNull(message = "La cantidad es obligatoria")
        @Min(value = 1, message = "La cantidad mínima es 1")
        @Max(value = 20, message = "La cantidad máxima por compra es 20") Integer cantidad
) {}
