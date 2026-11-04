package cl.duoc.eventos.service;

import cl.duoc.eventos.model.Compra;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Genera el archivo físico (PDF) del resumen de compra. */
@Service
public class ResumenPdfService {

    private static final DateTimeFormatter F_FECHA = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final DateTimeFormatter F_FECHA_HORA = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");
    private static final Color AZUL = new Color(0, 45, 98);

    public static String nombreArchivo(Long numeroResumen) {
        return "resumen-compra-" + numeroResumen + ".pdf";
    }

    public byte[] generar(Compra c) {
        try {
            return construir(c);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo generar el PDF del resumen N° " + c.getId(), e);
        }
    }

    private byte[] construir(Compra c) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 50, 50, 50, 50);
        PdfWriter.getInstance(doc, out);
        doc.open();

        Font titulo = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20, AZUL);
        Font sub = FontFactory.getFont(FontFactory.HELVETICA, 11, Color.DARK_GRAY);
        Font etiqueta = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
        Font valor = FontFactory.getFont(FontFactory.HELVETICA, 11);
        Font total = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, AZUL);

        doc.add(new Paragraph("Resumen de compra N° " + c.getId(), titulo));
        doc.add(new Paragraph("Sistema de registro y venta de entradas", sub));
        doc.add(Chunk.NEWLINE);

        PdfPTable t = new PdfPTable(2);
        t.setWidthPercentage(100);
        t.setWidths(new float[]{35, 65});
        fila(t, "Evento", c.getEvento().getNombre(), etiqueta, valor);
        fila(t, "Fecha del evento", c.getEvento().getFecha().format(F_FECHA), etiqueta, valor);
        if (c.getEvento().getLugar() != null) {
            fila(t, "Lugar", c.getEvento().getLugar(), etiqueta, valor);
        }
        fila(t, "Cliente", c.getNombreCliente(), etiqueta, valor);
        if (c.getEmailCliente() != null) {
            fila(t, "Email", c.getEmailCliente(), etiqueta, valor);
        }
        fila(t, "Fecha de compra", c.getFechaCompra().format(F_FECHA_HORA), etiqueta, valor);
        fila(t, "N° de entradas", String.valueOf(c.getCantidad()), etiqueta, valor);
        fila(t, "Precio unitario", clp(c.getPrecioUnitario()), etiqueta, valor);
        doc.add(t);

        doc.add(Chunk.NEWLINE);
        Paragraph p = new Paragraph("TOTAL: " + clp(c.getPrecioTotal()), total);
        p.setAlignment(Element.ALIGN_RIGHT);
        doc.add(p);

        doc.close();
        return out.toByteArray();
    }

    private void fila(PdfPTable t, String k, String v, Font fk, Font fv) {
        PdfPCell a = new PdfPCell(new Phrase(k, fk));
        a.setBackgroundColor(new Color(235, 240, 248));
        a.setPadding(7);
        PdfPCell b = new PdfPCell(new Phrase(v, fv));
        b.setPadding(7);
        t.addCell(a);
        t.addCell(b);
    }

    private String clp(BigDecimal monto) {
        NumberFormat nf = NumberFormat.getIntegerInstance(new Locale("es", "CL"));
        return "$" + nf.format(monto);
    }
}
