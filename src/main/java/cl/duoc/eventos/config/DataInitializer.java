package cl.duoc.eventos.config;

import cl.duoc.eventos.model.Evento;
import cl.duoc.eventos.repository.EventoRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Carga algunos eventos de ejemplo si la tabla está vacía (desactivable con app.datos-iniciales=false). */
@Configuration
public class DataInitializer {

    @Bean
    @ConditionalOnProperty(name = "app.datos-iniciales", havingValue = "true", matchIfMissing = true)
    CommandLineRunner cargarEventos(EventoRepository repo) {
        return args -> {
            if (repo.count() == 0) {
                repo.saveAll(List.of(
                        new Evento("Concierto Rock Andino", LocalDate.now().plusDays(30), new BigDecimal("25000"), "Movistar Arena"),
                        new Evento("Festival de Jazz", LocalDate.now().plusDays(45), new BigDecimal("18000"), "Teatro Caupolicán"),
                        new Evento("Stand Up Comedy Night", LocalDate.now().plusDays(15), new BigDecimal("12000"), "Teatro Nescafé de las Artes")
                ));
            }
        };
    }
}
