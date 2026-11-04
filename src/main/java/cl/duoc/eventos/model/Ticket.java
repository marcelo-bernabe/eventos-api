package cl.duoc.eventos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Ticket personalizado de una entrada. Una compra (reserva) de N entradas genera N tickets.
 * El registro se conserva al eliminar el archivo (estado ELIMINADO) para mantener el historial.
 */
@Entity
@Table(name = "TICKET")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String codigo;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "COMPRA_ID", nullable = false)
    private Compra compra;

    /** Posición del ticket dentro de la compra (1..cantidad). */
    @Column(name = "NUMERO_EN_COMPRA", nullable = false)
    private Integer numeroEnCompra;

    /** Identificador del usuario usado como carpeta en EFS y S3. */
    @Column(nullable = false, length = 120)
    private String usuario;

    @Column(name = "NOMBRE_TITULAR", nullable = false, length = 120)
    private String nombreTitular;

    @Column(length = 50)
    private String zona;

    @Column(length = 20)
    private String asiento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoTicket estado;

    /** Se incrementa cada vez que se modifica y regenera el archivo. */
    @Column(name = "VERSION_ARCHIVO", nullable = false)
    private Integer versionArchivo;

    @Column(name = "RUTA_EFS", length = 300)
    private String rutaEfs;

    @Column(name = "KEY_S3", length = 300)
    private String keyS3;

    @Column(name = "FECHA_GENERACION", nullable = false)
    private LocalDateTime fechaGeneracion;

    @Column(name = "FECHA_SUBIDA_S3")
    private LocalDateTime fechaSubidaS3;

    @Column(name = "FECHA_MODIFICACION")
    private LocalDateTime fechaModificacion;

    @Column(name = "FECHA_ELIMINACION")
    private LocalDateTime fechaEliminacion;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public Compra getCompra() { return compra; }
    public void setCompra(Compra compra) { this.compra = compra; }
    public Integer getNumeroEnCompra() { return numeroEnCompra; }
    public void setNumeroEnCompra(Integer numeroEnCompra) { this.numeroEnCompra = numeroEnCompra; }
    public String getUsuario() { return usuario; }
    public void setUsuario(String usuario) { this.usuario = usuario; }
    public String getNombreTitular() { return nombreTitular; }
    public void setNombreTitular(String nombreTitular) { this.nombreTitular = nombreTitular; }
    public String getZona() { return zona; }
    public void setZona(String zona) { this.zona = zona; }
    public String getAsiento() { return asiento; }
    public void setAsiento(String asiento) { this.asiento = asiento; }
    public EstadoTicket getEstado() { return estado; }
    public void setEstado(EstadoTicket estado) { this.estado = estado; }
    public Integer getVersionArchivo() { return versionArchivo; }
    public void setVersionArchivo(Integer versionArchivo) { this.versionArchivo = versionArchivo; }
    public String getRutaEfs() { return rutaEfs; }
    public void setRutaEfs(String rutaEfs) { this.rutaEfs = rutaEfs; }
    public String getKeyS3() { return keyS3; }
    public void setKeyS3(String keyS3) { this.keyS3 = keyS3; }
    public LocalDateTime getFechaGeneracion() { return fechaGeneracion; }
    public void setFechaGeneracion(LocalDateTime fechaGeneracion) { this.fechaGeneracion = fechaGeneracion; }
    public LocalDateTime getFechaSubidaS3() { return fechaSubidaS3; }
    public void setFechaSubidaS3(LocalDateTime fechaSubidaS3) { this.fechaSubidaS3 = fechaSubidaS3; }
    public LocalDateTime getFechaModificacion() { return fechaModificacion; }
    public void setFechaModificacion(LocalDateTime fechaModificacion) { this.fechaModificacion = fechaModificacion; }
    public LocalDateTime getFechaEliminacion() { return fechaEliminacion; }
    public void setFechaEliminacion(LocalDateTime fechaEliminacion) { this.fechaEliminacion = fechaEliminacion; }
}
