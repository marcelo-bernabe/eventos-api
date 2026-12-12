package cl.duoc.eventos.dto;

import java.time.Instant;

/** Mensaje que se guarda en la cola 2: el contenido original y el motivo del error. */
public record MensajeError(
        String origen,
        String motivo,
        String contenidoOriginal,
        Instant fechaError
) {}
