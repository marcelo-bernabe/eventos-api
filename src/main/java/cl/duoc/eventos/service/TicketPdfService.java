package cl.duoc.eventos.service;

import cl.duoc.eventos.model.Compra;
import cl.duoc.eventos.model.Ticket;
import com.lowagie.text.*;
import com.lowagie.text.pdf.Barcode128;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Genera el archivo físico (PDF) del ticket personalizado. */
@Service
public class TicketPdfService {

    private static final DateTimeFormatter F_FECHA = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final DateTimeFormatter F_FECHA_HORA = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");
    private static final Color AZUL = new Color(0, 45, 98);

    public static String nombreArchivo(Ticket t) {
        return String.format("ticket%03d.pdf", t.getId());
    }

    public byte[] generar(Ticket t) {
        try {
            return construir(t);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo generar el PDF del ticket " + t.getId(), e);
        }
    }

    private byte[] construir(Ticket t) throws Exception {
        Compra c = t.getCompra();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A5.rotate(), 36, 36, 36, 36);
        PdfWriter writer = PdfWriter.getInstance(doc, out);
        doc.open();

        Font titulo = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, AZUL);
        Font sub = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.DARK_GRAY);
        Font etiqueta = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
        Font valor = FontFactory.getFont(FontFactory.HELVETICA, 10);
        Font pie = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8, Color.GRAY);

        doc.add(new Paragraph(c.getEvento().getNombre(), titulo));
        doc.add(new Paragraph("Ticket " + t.getNumeroEnCompra() + " de " + c.getCantidad()
                + "  ·  Reserva N° " + c.getId(), sub));
        doc.add(Chunk.NEWLINE);

        PdfPTable tabla = new PdfPTable(2);
        tabla.setWidthPercentage(100);
        tabla.setWidths(new float[]{30, 70});
        fila(tabla, "Titular", t.getNombreTitular(), etiqueta, valor);
        fila(tabla, "Usuario", t.getUsuario(), etiqueta, valor);
        fila(tabla, "Fecha del evento", c.getEvento().getFecha().format(F_FECHA), etiqueta, valor);
        if (c.getEvento().getLugar() != null) {
            fila(tabla, "Lugar", c.getEvento().getLugar(), etiqueta, valor);
        }
        fila(tabla, "Zona", t.getZona() == null ? "General" : t.getZona(), etiqueta, valor);
        fila(tabla, "Asiento", t.getAsiento() == null ? "Sin numerar" : t.getAsiento(), etiqueta, valor);
        fila(tabla, "Precio", "$" + NumberFormat.getIntegerInstance(new Locale("es", "CL"))
                .format(c.getPrecioUnitario()), etiqueta, valor);
        fila(tabla, "Código", t.getCodigo(), etiqueta, valor);
        doc.add(tabla);

        Barcode128 barcode = new Barcode128();
        barcode.setCode(t.getCodigo());
        Image img = barcode.createImageWithBarcode(writer.getDirectContent(), null, null);
        img.setAlignment(Element.ALIGN_CENTER);
        img.setSpacingBefore(10);
        doc.add(img);

        LocalDateTime emitido = t.getFechaModificacion() != null ? t.getFechaModificacion() : t.getFechaGeneracion();
        doc.add(new Paragraph("Versión " + t.getVersionArchivo() + " · emitido el "
                + emitido.format(F_FECHA_HORA), pie));

        doc.close();
        return out.toByteArray();
    }

    private void fila(PdfPTable t, String k, String v, Font fk, Font fv) {
        PdfPCell a = new PdfPCell(new Phrase(k, fk));
        a.setBackgroundColor(new Color(235, 240, 248));
        a.setPadding(5);
        PdfPCell b = new PdfPCell(new Phrase(v, fv));
        b.setPadding(5);
        t.addCell(a);
        t.addCell(b);
    }
}
