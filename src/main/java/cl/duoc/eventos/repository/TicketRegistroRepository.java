package cl.duoc.eventos.repository;

import cl.duoc.eventos.model.TicketRegistro;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRegistroRepository extends JpaRepository<TicketRegistro, Long> {
}
