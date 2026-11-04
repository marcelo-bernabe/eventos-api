package cl.duoc.eventos.model;

/** Ciclo de vida del archivo del ticket: EFS (temporal) -> S3 -> eliminado. */
public enum EstadoTicket {
    GENERADO,
    SUBIDO_S3,
    ELIMINADO
}
