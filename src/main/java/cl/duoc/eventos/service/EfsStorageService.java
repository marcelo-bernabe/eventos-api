package cl.duoc.eventos.service;

import cl.duoc.eventos.dto.ArchivoEfsResponse;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Almacenamiento temporal de los tickets en el EFS asociado al microservicio.
 * En la EC2 el EFS se monta en /mnt/efs y se pasa al contenedor como volumen en /app/efs.
 * Las rutas relativas son las mismas que las keys de S3: evento{id}/{usuario}/ticket{NNN}.pdf
 */
@Service
public class EfsStorageService {

    private static final Logger log = LoggerFactory.getLogger(EfsStorageService.class);

    private final Path base;

    public EfsStorageService(@Value("${app.efs.path}") String basePath) {
        this.base = Paths.get(basePath).toAbsolutePath().normalize();
    }

    @PostConstruct
    void init() {
        try {
            Files.createDirectories(base);
            log.info("Almacenamiento EFS en {}", base);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo crear el directorio EFS " + base, e);
        }
    }

    public Path getBase() {
        return base;
    }

    /** Escribe (o sobrescribe) el archivo y devuelve su ruta absoluta. */
    public String guardar(String rutaRelativa, byte[] contenido) {
        Path destino = resolver(rutaRelativa);
        try {
            Files.createDirectories(destino.getParent());
            Path tmp = destino.resolveSibling(destino.getFileName() + ".tmp");
            Files.write(tmp, contenido);
            Files.move(tmp, destino, StandardCopyOption.REPLACE_EXISTING);
            return destino.toString();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo escribir en EFS: " + destino, e);
        }
    }

    public boolean existe(String rutaRelativa) {
        return Files.isRegularFile(resolver(rutaRelativa));
    }

    public byte[] leer(String rutaRelativa) {
        try {
            return Files.readAllBytes(resolver(rutaRelativa));
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer desde EFS: " + rutaRelativa, e);
        }
    }

    /** Elimina el archivo y las carpetas que queden vacías. Devuelve true si existía. */
    public boolean eliminar(String rutaRelativa) {
        Path archivo = resolver(rutaRelativa);
        try {
            boolean borrado = Files.deleteIfExists(archivo);
            Path dir = archivo.getParent();
            while (dir != null && !dir.equals(base) && esVacio(dir)) {
                Files.delete(dir);
                dir = dir.getParent();
            }
            return borrado;
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo eliminar de EFS: " + archivo, e);
        }
    }

    /** Lista los archivos almacenados en EFS (opcionalmente bajo un prefijo, ej. "evento1/"). */
    public List<ArchivoEfsResponse> listar(String prefijo) {
        Path desde = (prefijo == null || prefijo.isBlank()) ? base : resolver(prefijo);
        if (!Files.isDirectory(desde)) {
            return List.of();
        }
        try (Stream<Path> s = Files.walk(desde)) {
            return s.filter(Files::isRegularFile)
                    .filter(p -> !p.getFileName().toString().endsWith(".tmp"))
                    .sorted(Comparator.naturalOrder())
                    .map(this::info)
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo listar EFS: " + desde, e);
        }
    }

    private ArchivoEfsResponse info(Path p) {
        try {
            String relativa = base.relativize(p).toString().replace('\\', '/');
            Instant modificado = Files.getLastModifiedTime(p).toInstant();
            return new ArchivoEfsResponse(relativa, p.toString(), Files.size(p), modificado);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private boolean esVacio(Path dir) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            return s.findAny().isEmpty();
        }
    }

    /** Resuelve la ruta relativa impidiendo salir del directorio base (path traversal). */
    private Path resolver(String rutaRelativa) {
        Path p = base.resolve(rutaRelativa).normalize();
        if (!p.startsWith(base)) {
            throw new IllegalArgumentException("Ruta fuera del almacenamiento EFS: " + rutaRelativa);
        }
        return p;
    }
}
