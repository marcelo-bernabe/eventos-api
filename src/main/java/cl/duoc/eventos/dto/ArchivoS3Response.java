package cl.duoc.eventos.dto;

import java.time.Instant;

public record ArchivoS3Response(
        String mensaje,
        String bucket,
        String carpeta,
        String key,
        Long tamanoBytes,
        Instant ultimaModificacion
) {}
