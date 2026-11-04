package cl.duoc.eventos.controller;

import cl.duoc.eventos.dto.ArchivoS3Response;
import cl.duoc.eventos.model.Compra;
import cl.duoc.eventos.service.CompraService;
import cl.duoc.eventos.service.ResumenPdfService;
import cl.duoc.eventos.service.S3StorageService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Semana 2: archivo físico del resumen de compra y su gestión en AWS S3.
 */
@RestController
@RequestMapping("/api/resumenes")
public class ResumenController {

    private final CompraService compraService;
    private final ResumenPdfService pdfService;
    private final S3StorageService s3Service;

    public ResumenController(CompraService compraService, ResumenPdfService pdfService, S3StorageService s3Service) {
        this.compraService = compraService;
        this.pdfService = pdfService;
        this.s3Service = s3Service;
    }

    /** Genera el PDF del resumen para guardarlo en el computador (Postman: "Send and Download"). */
    @GetMapping("/{numeroResumen}/archivo")
    public ResponseEntity<byte[]> generarArchivo(@PathVariable Long numeroResumen) {
        Compra compra = compraService.obtener(numeroResumen);
        return pdf(pdfService.generar(compra), ResumenPdfService.nombreArchivo(numeroResumen));
    }

    /**
     * Sube el resumen a S3 en la carpeta {numeroResumen}/.
     * Si se envía un archivo (form-data, campo "archivo") se sube ese; si no, se genera desde la BD.
     */
    @PostMapping("/{numeroResumen}/s3")
    public ResponseEntity<ArchivoS3Response> subir(@PathVariable Long numeroResumen,
                                                   @RequestParam(value = "archivo", required = false) MultipartFile archivo) throws IOException {
        byte[] contenido = contenido(numeroResumen, archivo);
        return ResponseEntity.status(HttpStatus.CREATED).body(s3Service.subir(numeroResumen, contenido));
    }

    /**
     * Modifica (reemplaza) el resumen existente en S3.
     * Con archivo: reemplaza por el PDF enviado. Sin archivo: regenera con los datos actuales de la BD
     * (útil después de corregir la compra con PUT /api/compras/{n}).
     */
    @PutMapping("/{numeroResumen}/s3")
    public ArchivoS3Response modificar(@PathVariable Long numeroResumen,
                                       @RequestParam(value = "archivo", required = false) MultipartFile archivo) throws IOException {
        byte[] contenido = contenido(numeroResumen, archivo);
        return s3Service.actualizar(numeroResumen, contenido);
    }

    /** Descarga el resumen desde S3. */
    @GetMapping("/{numeroResumen}/s3")
    public ResponseEntity<byte[]> descargar(@PathVariable Long numeroResumen) {
        return pdf(s3Service.descargar(numeroResumen), ResumenPdfService.nombreArchivo(numeroResumen));
    }

    /** Elimina el resumen (y su carpeta) del bucket, validando que exista. */
    @DeleteMapping("/{numeroResumen}/s3")
    public Map<String, Object> eliminar(@PathVariable Long numeroResumen) {
        String key = s3Service.key(numeroResumen);
        s3Service.eliminar(numeroResumen);
        return Map.of("mensaje", "Resumen N° " + numeroResumen + " eliminado de S3", "key", key);
    }

    /** Consulta los archivos almacenados en el bucket. */
    @GetMapping("/s3")
    public List<ArchivoS3Response> listar() {
        return s3Service.listar();
    }

    private byte[] contenido(Long numeroResumen, MultipartFile archivo) throws IOException {
        Compra compra = compraService.obtener(numeroResumen); // valida que el resumen exista en la BD
        if (archivo == null || archivo.isEmpty()) {
            return pdfService.generar(compra);
        }
        String nombre = archivo.getOriginalFilename() == null ? "" : archivo.getOriginalFilename().toLowerCase();
        byte[] bytes = archivo.getBytes();
        boolean esPdf = nombre.endsWith(".pdf") && bytes.length > 4
                && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F';
        if (!esPdf) {
            throw new IllegalArgumentException("El archivo debe ser un PDF válido (.pdf)");
        }
        return bytes;
    }

    private ResponseEntity<byte[]> pdf(byte[] bytes, String nombre) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(nombre).build().toString())
                .body(bytes);
    }
}
