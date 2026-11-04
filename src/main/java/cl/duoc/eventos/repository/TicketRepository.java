package cl.duoc.eventos.repository;

import cl.duoc.eventos.model.EstadoTicket;
import cl.duoc.eventos.model.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

public interface TicketRepository extends JpaRepository<Ticket, Long>, JpaSpecificationExecutor<Ticket> {

    List<Ticket> findByCompraEventoId(Long eventoId);

    boolean existsByCompraIdAndEstadoNot(Long compraId, EstadoTicket estado);
}
