package cl.duoc.eventos;

import cl.duoc.eventos.model.Compra;
import cl.duoc.eventos.model.Evento;
import cl.duoc.eventos.service.ResumenPdfService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class ResumenPdfServiceTest {

    @Test
    void generaUnPdfValido() {
        Evento e = new Evento("Concierto", LocalDate.now(), new BigDecimal("10000"), "Arena");
        e.setId(1L);
        Compra c = new Compra();
        c.setId(7L);
        c.setEvento(e);
        c.setNombreCliente("Ana");
        c.setCantidad(3);
        c.setPrecioUnitario(new BigDecimal("10000"));
        c.setPrecioTotal(new BigDecimal("30000"));
        c.setFechaCompra(LocalDateTime.now());

        byte[] pdf = new ResumenPdfService().generar(c);

        assertTrue(pdf.length > 500);
        assertEquals("%PDF", new String(pdf, 0, 4));
        assertEquals("resumen-compra-7.pdf", ResumenPdfService.nombreArchivo(7L));
    }
}
