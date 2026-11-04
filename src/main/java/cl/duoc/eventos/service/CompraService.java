package cl.duoc.eventos.service;

import cl.duoc.eventos.dto.CompraRequest;
import cl.duoc.eventos.exception.NotFoundException;
import cl.duoc.eventos.model.Compra;
import cl.duoc.eventos.model.Evento;
import cl.duoc.eventos.repository.CompraRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class CompraService {

    private final CompraRepository repo;
    private final EventoService eventoService;

    public CompraService(CompraRepository repo, EventoService eventoService) {
        this.repo = repo;
        this.eventoService = eventoService;
    }

    @Transactional
    public Compra comprar(CompraRequest req) {
        Compra c = new Compra();
        aplicarDatos(c, req);
        c.setFechaCompra(LocalDateTime.now());
        return repo.save(c);
    }

    /** Corrige una compra (p. ej. cantidad mal ingresada) y recalcula los totales. */
    @Transactional
    public Compra actualizar(Long id, CompraRequest req) {
        Compra c = obtener(id);
        aplicarDatos(c, req);
        return repo.save(c);
    }

    public Compra obtener(Long numeroResumen) {
        return repo.findById(numeroResumen)
                .orElseThrow(() -> new NotFoundException("No existe el resumen de compra N° " + numeroResumen));
    }

    public List<Compra> listar() {
        return repo.findAll();
    }

    private void aplicarDatos(Compra c, CompraRequest req) {
        Evento evento = eventoService.obtener(req.eventoId());
        BigDecimal unitario = evento.getPrecio();
        c.setEvento(evento);
        c.setNombreCliente(req.nombreCliente());
        c.setEmailCliente(req.emailCliente());
        c.setCantidad(req.cantidad());
        c.setPrecioUnitario(unitario);
        c.setPrecioTotal(unitario.multiply(BigDecimal.valueOf(req.cantidad())));
    }
}
