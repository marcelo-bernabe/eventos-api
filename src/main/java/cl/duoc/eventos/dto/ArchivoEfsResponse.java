package cl.duoc.eventos.dto;

import java.time.Instant;

public record ArchivoEfsResponse(
        String rutaRelativa,
        String rutaAbsoluta,
        Long tamanoBytes,
        Instant ultimaModificacion
) {}
