package cl.duoc.eventos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Detalles modificables del ticket (el archivo se regenera en EFS y se actualiza en S3). */
public record TicketUpdateRequest(
        @NotBlank(message = "El nombre del titular es obligatorio")
        @Size(max = 120, message = "El nombre admite hasta 120 caracteres") String nombreTitular,
        @Size(max = 50, message = "La zona admite hasta 50 caracteres") String zona,
        @Size(max = 20, message = "El asiento admite hasta 20 caracteres") String asiento
) {}
