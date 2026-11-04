package cl.duoc.eventos.service;

import cl.duoc.eventos.dto.EstadisticaEventoResponse;
import cl.duoc.eventos.model.Compra;
import cl.duoc.eventos.model.EstadoTicket;
import cl.duoc.eventos.model.Evento;
import cl.duoc.eventos.model.Ticket;
import cl.duoc.eventos.repository.CompraRepository;
import cl.duoc.eventos.repository.TicketRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Reporte de ventas y reservas por evento. */
@Service
public class EstadisticaService {

    private final EventoService eventoService;
    private final CompraRepository compraRepo;
    private final TicketRepository ticketRepo;

    public EstadisticaService(EventoService eventoService, CompraRepository compraRepo, TicketRepository ticketRepo) {
        this.eventoService = eventoService;
        this.compraRepo = compraRepo;
        this.ticketRepo = ticketRepo;
    }

    public List<EstadisticaEventoResponse> todos() {
        return eventoService.listar().stream().map(this::calcular).toList();
    }

    public EstadisticaEventoResponse deEvento(Long eventoId) {
        return calcular(eventoService.obtener(eventoId));
    }

    private EstadisticaEventoResponse calcular(Evento e) {
        List<Compra> compras = compraRepo.findByEventoId(e.getId());
        List<Ticket> tickets = ticketRepo.findByCompraEventoId(e.getId());

        Set<Long> reservasConTicket = tickets.stream()
                .filter(t -> t.getEstado() != EstadoTicket.ELIMINADO)
                .map(t -> t.getCompra().getId())
                .collect(Collectors.toSet());
        long entradas = compras.stream().mapToLong(Compra::getCantidad).sum();
        BigDecimal monto = compras.stream().map(Compra::getPrecioTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        long clientes = compras.stream()
                .map(c -> (c.getEmailCliente() != null ? c.getEmailCliente() : c.getNombreCliente()).toLowerCase(Locale.ROOT))
                .distinct()
                .count();

        return new EstadisticaEventoResponse(
                e.getId(),
                e.getNombre(),
                e.getFecha(),
                e.getPrecio(),
                compras.size(),
                reservasConTicket.size(),
                compras.size() - reservasConTicket.size(),
                entradas,
                monto,
                clientes,
                tickets.size(),
                contar(tickets, EstadoTicket.GENERADO) + contar(tickets, EstadoTicket.SUBIDO_S3),
                contar(tickets, EstadoTicket.SUBIDO_S3),
                contar(tickets, EstadoTicket.GENERADO),
                contar(tickets, EstadoTicket.ELIMINADO));
    }

    private long contar(List<Ticket> tickets, EstadoTicket estado) {
        return tickets.stream().filter(t -> t.getEstado() == estado).count();
    }
}
