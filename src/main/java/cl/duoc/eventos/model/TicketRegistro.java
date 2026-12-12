package cl.duoc.eventos.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Semana 8: registro de cada mensaje consumido desde la cola 1.
 * Se guarda en una tabla distinta a las de las sumativas anteriores (TICKET_REGISTRO_COLA).
 */
@Entity
@Table(name = "TICKET_REGISTRO_COLA")
public class TicketRegistro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String operacion;

    @Column(name = "TICKET_ID", nullable = false)
    private Long ticketId;

    @Column(nullable = false, length = 20)
    private String codigo;

    @Column(name = "NUMERO_RESUMEN")
    private Long numeroResumen;

    @Column(name = "EVENTO_ID", nullable = false)
    private Long eventoId;

    @Column(length = 150)
    private String evento;

    @Column(name = "FECHA_EVENTO")
    private LocalDate fechaEvento;

    @Column(length = 120)
    private String usuario;

    @Column(name = "NOMBRE_TITULAR", length = 120)
    private String nombreTitular;

    @Column(length = 50)
    private String zona;

    @Column(length = 20)
    private String asiento;

    @Column(precision = 12, scale = 2)
    private BigDecimal precio;

    @Column(name = "ESTADO_TICKET", length = 20)
    private String estadoTicket;

    @Column(name = "VERSION_ARCHIVO")
    private Integer versionArchivo;

    @Column(name = "KEY_S3", length = 300)
    private String keyS3;

    @Column(name = "FECHA_MENSAJE")
    private Instant fechaMensaje;

    @Column(name = "FECHA_PROCESADO", nullable = false)
    private LocalDateTime fechaProcesado;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getOperacion() { return operacion; }
    public void setOperacion(String operacion) { this.operacion = operacion; }
    public Long getTicketId() { return ticketId; }
    public void setTicketId(Long ticketId) { this.ticketId = ticketId; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public Long getNumeroResumen() { return numeroResumen; }
    public void setNumeroResumen(Long numeroResumen) { this.numeroResumen = numeroResumen; }
    public Long getEventoId() { return eventoId; }
    public void setEventoId(Long eventoId) { this.eventoId = eventoId; }
    public String getEvento() { return evento; }
    public void setEvento(String evento) { this.evento = evento; }
    public LocalDate getFechaEvento() { return fechaEvento; }
    public void setFechaEvento(LocalDate fechaEvento) { this.fechaEvento = fechaEvento; }
    public String getUsuario() { return usuario; }
    public void setUsuario(String usuario) { this.usuario = usuario; }
    public String getNombreTitular() { return nombreTitular; }
    public void setNombreTitular(String nombreTitular) { this.nombreTitular = nombreTitular; }
    public String getZona() { return zona; }
    public void setZona(String zona) { this.zona = zona; }
    public String getAsiento() { return asiento; }
    public void setAsiento(String asiento) { this.asiento = asiento; }
    public BigDecimal getPrecio() { return precio; }
    public void setPrecio(BigDecimal precio) { this.precio = precio; }
    public String getEstadoTicket() { return estadoTicket; }
    public void setEstadoTicket(String estadoTicket) { this.estadoTicket = estadoTicket; }
    public Integer getVersionArchivo() { return versionArchivo; }
    public void setVersionArchivo(Integer versionArchivo) { this.versionArchivo = versionArchivo; }
    public String getKeyS3() { return keyS3; }
    public void setKeyS3(String keyS3) { this.keyS3 = keyS3; }
    public Instant getFechaMensaje() { return fechaMensaje; }
    public void setFechaMensaje(Instant fechaMensaje) { this.fechaMensaje = fechaMensaje; }
    public LocalDateTime getFechaProcesado() { return fechaProcesado; }
    public void setFechaProcesado(LocalDateTime fechaProcesado) { this.fechaProcesado = fechaProcesado; }
}
