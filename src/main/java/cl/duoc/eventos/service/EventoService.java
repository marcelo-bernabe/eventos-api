package cl.duoc.eventos.service;

import cl.duoc.eventos.dto.EventoRequest;
import cl.duoc.eventos.exception.NotFoundException;
import cl.duoc.eventos.model.Evento;
import cl.duoc.eventos.repository.EventoRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class EventoService {

    private final EventoRepository repo;

    public EventoService(EventoRepository repo) {
        this.repo = repo;
    }

    public List<Evento> listar() {
        return repo.findAll(Sort.by("fecha"));
    }

    public Evento obtener(Long id) {
        return repo.findById(id)
                .orElseThrow(() -> new NotFoundException("No existe el evento con id " + id));
    }

    public Evento crear(EventoRequest req) {
        return repo.save(new Evento(req.nombre(), req.fecha(), req.precio(), req.lugar()));
    }
}
