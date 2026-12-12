package cl.duoc.eventos.service;

import cl.duoc.eventos.dto.ArchivoEfsResponse;
import cl.duoc.eventos.dto.ArchivoS3Response;
import cl.duoc.eventos.dto.TicketGenerarRequest;
import cl.duoc.eventos.dto.TicketUpdateRequest;
import cl.duoc.eventos.exception.ConflictException;
import cl.duoc.eventos.exception.NotFoundException;
import cl.duoc.eventos.model.Compra;
import cl.duoc.eventos.model.EstadoTicket;
import cl.duoc.eventos.model.Ticket;
import cl.duoc.eventos.repository.TicketRepository;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.core.exception.SdkException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Ciclo de vida de los tickets:
 *  1) Se generan en el EFS:  {EFS}/evento{id}/{usuario}/ticket{NNN}.pdf
 *  2) Se suben a S3 con la misma ruta (automático al generar, o manual).
 *  3) Se pueden modificar (se regenera el PDF en EFS y se reemplaza en S3), descargar y eliminar.
 */
@Service
public class TicketService {

    private static final Logger log = LoggerFactory.getLogger(TicketService.class);

    private final TicketRepository repo;
    private final CompraService compraService;
    private final TicketPdfService pdfService;
    private final EfsStorageService efs;
    private final S3StorageService s3;
    private final TicketColaProducer cola;
    private final boolean subidaAutomatica;

    public TicketService(TicketRepository repo, CompraService compraService, TicketPdfService pdfService,
                         EfsStorageService efs, S3StorageService s3, TicketColaProducer cola,
                         @Value("${app.tickets.subida-automatica:true}") boolean subidaAutomatica) {
        this.repo = repo;
        this.compraService = compraService;
        this.pdfService = pdfService;
        this.efs = efs;
        this.s3 = s3;
        this.cola = cola;
        this.subidaAutomatica = subidaAutomatica;
    }

    // ---------- Rutas ----------

    /** Ruta relativa común a EFS y S3: evento{id}/{usuario}/ticket{NNN}.pdf */
    public static String ruta(Ticket t) {
        return carpetaEvento(t.getCompra().getEvento().getId()) + t.getUsuario() + "/" + TicketPdfService.nombreArchivo(t);
    }

    public static String carpetaEvento(Long eventoId) {
        return "evento" + eventoId + "/";
    }

    /** Convierte el email (o nombre) del cliente en un nombre de carpeta seguro. */
    public static String usuario(String valor) {
        if (valor == null) return "";
        String s = Normalizer.normalize(valor.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replace("@", "_")
                .replaceAll("[^a-z0-9._-]+", "-")
                .replaceAll("^[.-]+|[.-]+$", "");
        return s.length() > 100 ? s.substring(0, 100) : s;
    }

    // ---------- Generar ----------

    @Transactional
    public List<Ticket> generar(TicketGenerarRequest req, Boolean subirS3) {
        Compra compra = compraService.obtener(req.numeroResumen());
        if (repo.existsByCompraIdAndEstadoNot(compra.getId(), EstadoTicket.ELIMINADO)) {
            throw new ConflictException("La reserva N° " + compra.getId() + " ya tiene tickets generados. "
                    + "Consulta GET /api/tickets/historial?numeroResumen=" + compra.getId());
        }
        String usuario = usuario(compra.getEmailCliente() != null && !compra.getEmailCliente().isBlank()
                ? compra.getEmailCliente() : compra.getNombreCliente());
        if (usuario.isEmpty()) {
            usuario = "usuario" + compra.getId();
        }
        String zona = req.zona() == null || req.zona().isBlank() ? "General" : req.zona().trim();

        List<Ticket> tickets = new ArrayList<>();
        for (int i = 1; i <= compra.getCantidad(); i++) {
            Ticket t = new Ticket();
            t.setCompra(compra);
            t.setNumeroEnCompra(i);
            t.setUsuario(usuario);
            t.setNombreTitular(compra.getNombreCliente());
            t.setZona(zona);
            t.setCodigo(UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT));
            t.setEstado(EstadoTicket.GENERADO);
            t.setVersionArchivo(1);
            t.setFechaGeneracion(LocalDateTime.now());
            repo.save(t); // asigna el id usado en el nombre del archivo
            t.setRutaEfs(efs.guardar(ruta(t), pdfService.generar(t)));
            tickets.add(t);
        }

        if (subirS3 != null ? subirS3 : subidaAutomatica) {
            for (Ticket t : tickets) {
                try {
                    subirArchivo(t);
                } catch (SdkException e) {
                    // El ticket queda en EFS (estado GENERADO) y se puede subir después con POST /api/tickets/{id}/s3
                    log.warn("No se pudo subir automáticamente el ticket {} a S3: {}", t.getId(), e.getMessage());
                }
            }
        }
        tickets.forEach(t -> cola.publicar(t, "GENERADO"));
        return tickets;
    }

    // ---------- Subir a S3 ----------

    @Transactional
    public ArchivoS3Response subir(Long id) {
        Ticket t = activo(id);
        if (t.getEstado() == EstadoTicket.SUBIDO_S3 && s3.existeKey(ruta(t))) {
            throw new ConflictException("El ticket " + id + " ya está en S3 (" + ruta(t)
                    + "). Para cambiarlo usa PUT /api/tickets/" + id);
        }
        subirArchivo(t);
        cola.publicar(t, "SUBIDO_S3");
        return s3.infoKey(t.getKeyS3(), "Ticket subido correctamente a S3");
    }

    /** Sube todos los tickets que aún están solo en EFS (filtrables por evento y/o usuario). */
    @Transactional
    public List<Ticket> subirPendientes(Long eventoId, String usuario) {
        List<Ticket> pendientes = historial(eventoId, usuario, EstadoTicket.GENERADO, null, null, null);
        pendientes.forEach(t -> {
            subirArchivo(t);
            cola.publicar(t, "SUBIDO_S3");
        });
        return pendientes;
    }

    private void subirArchivo(Ticket t) {
        String ruta = ruta(t);
        byte[] contenido;
        if (efs.existe(ruta)) {
            contenido = efs.leer(ruta);
        } else {
            // El temporal ya se limpió: se regenera en EFS antes de subir
            contenido = pdfService.generar(t);
            t.setRutaEfs(efs.guardar(ruta, contenido));
        }
        s3.putPdf(ruta, contenido);
        t.setKeyS3(ruta);
        t.setEstado(EstadoTicket.SUBIDO_S3);
        t.setFechaSubidaS3(LocalDateTime.now());
    }

    // ---------- Modificar ----------

    @Transactional
    public Ticket modificar(Long id, TicketUpdateRequest req) {
        Ticket t = activo(id);
        t.setNombreTitular(req.nombreTitular().trim());
        if (req.zona() != null && !req.zona().isBlank()) {
            t.setZona(req.zona().trim());
        }
        if (req.asiento() != null) {
            t.setAsiento(req.asiento().isBlank() ? null : req.asiento().trim());
        }
        t.setVersionArchivo(t.getVersionArchivo() + 1);
        t.setFechaModificacion(LocalDateTime.now());

        String ruta = ruta(t);
        byte[] contenido = pdfService.generar(t);
        t.setRutaEfs(efs.guardar(ruta, contenido));
        if (t.getEstado() == EstadoTicket.SUBIDO_S3) {
            s3.putPdf(ruta, contenido); // reemplaza el objeto existente en S3
            t.setFechaSubidaS3(LocalDateTime.now());
        }
        cola.publicar(t, "MODIFICADO");
        return t;
    }

    // ---------- Descargar ----------

    public byte[] descargar(Long id) {
        Ticket t = activo(id);
        if (t.getEstado() != EstadoTicket.SUBIDO_S3 || !s3.existeKey(ruta(t))) {
            throw new NotFoundException("El ticket " + id + " no está en S3. Súbelo con POST /api/tickets/" + id + "/s3");
        }
        return s3.getBytes(ruta(t));
    }

    /** Descarga en un ZIP todos los tickets en S3 de un evento y/o usuario. */
    public byte[] descargarZip(Long eventoId, String usuario) {
        if (eventoId == null && (usuario == null || usuario.isBlank())) {
            throw new IllegalArgumentException("Indica eventoId y/o usuario");
        }
        List<Ticket> tickets = historial(eventoId, usuario, EstadoTicket.SUBIDO_S3, null, null, null);
        if (tickets.isEmpty()) {
            throw new NotFoundException("No hay tickets en S3 para eventoId=" + eventoId + ", usuario=" + usuario);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Ticket t : tickets) {
                zip.putNextEntry(new ZipEntry(ruta(t)));
                zip.write(s3.getBytes(ruta(t)));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo crear el ZIP", e);
        }
        return out.toByteArray();
    }

    // ---------- Eliminar ----------

    @Transactional
    public Ticket eliminar(Long id) {
        Ticket t = activo(id);
        String ruta = ruta(t);
        if (s3.existeKey(ruta)) {
            s3.borrarKey(ruta);
        }
        efs.eliminar(ruta);
        t.setEstado(EstadoTicket.ELIMINADO);
        t.setFechaEliminacion(LocalDateTime.now());
        cola.publicar(t, "ELIMINADO");
        return t;
    }

    /** Libera el almacenamiento temporal: borra de EFS los tickets que ya están respaldados en S3. */
    public int limpiarEfs() {
        int borrados = 0;
        for (Ticket t : historial(null, null, EstadoTicket.SUBIDO_S3, null, null, null)) {
            String ruta = ruta(t);
            if (efs.existe(ruta) && s3.existeKey(ruta) && efs.eliminar(ruta)) {
                borrados++;
            }
        }
        return borrados;
    }

    // ---------- Consultas ----------

    public Ticket obtener(Long id) {
        return repo.findById(id).orElseThrow(() -> new NotFoundException("No existe el ticket " + id));
    }

    private Ticket activo(Long id) {
        Ticket t = obtener(id);
        if (t.getEstado() == EstadoTicket.ELIMINADO) {
            throw new NotFoundException("El ticket " + id + " fue eliminado el " + t.getFechaEliminacion());
        }
        return t;
    }

    /** Historial de tickets generados con filtros opcionales (fechas sobre la fecha de generación). */
    public List<Ticket> historial(Long eventoId, String usuario, EstadoTicket estado, Long numeroResumen,
                                  LocalDate desde, LocalDate hasta) {
        String u = usuario == null || usuario.isBlank() ? null : usuario(usuario);
        Specification<Ticket> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (eventoId != null) p.add(cb.equal(root.get("compra").get("evento").get("id"), eventoId));
            if (u != null) p.add(cb.equal(root.get("usuario"), u));
            if (estado != null) p.add(cb.equal(root.get("estado"), estado));
            if (numeroResumen != null) p.add(cb.equal(root.get("compra").get("id"), numeroResumen));
            if (desde != null) p.add(cb.greaterThanOrEqualTo(root.get("fechaGeneracion"), desde.atStartOfDay()));
            if (hasta != null) p.add(cb.lessThan(root.get("fechaGeneracion"), hasta.plusDays(1).atStartOfDay()));
            return cb.and(p.toArray(new Predicate[0]));
        };
        return repo.findAll(spec, Sort.by("id"));
    }

    public List<ArchivoS3Response> listarS3(Long eventoId, String usuario) {
        String u = usuario == null || usuario.isBlank() ? null : usuario(usuario);
        return s3.listar(eventoId == null ? "evento" : carpetaEvento(eventoId)).stream()
                .filter(a -> u == null || a.key().contains("/" + u + "/"))
                .toList();
    }

    public List<ArchivoEfsResponse> listarEfs(Long eventoId, String usuario) {
        String u = usuario == null || usuario.isBlank() ? null : usuario(usuario);
        return efs.listar(eventoId == null ? null : carpetaEvento(eventoId)).stream()
                .filter(a -> u == null || a.rutaRelativa().contains("/" + u + "/"))
                .toList();
    }
}
