package cl.duoc.eventos.service;

import cl.duoc.eventos.dto.ArchivoS3Response;
import cl.duoc.eventos.exception.ConflictException;
import cl.duoc.eventos.exception.NotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Operaciones sobre el bucket S3.
 * Resúmenes (S2):  {numeroResumen}/resumen-compra-{numeroResumen}.pdf
 * Tickets (S3):    evento{eventoId}/{usuario}/ticket{NNN}.pdf
 */
@Service
public class S3StorageService {

    private static final String CONTENT_TYPE_PDF = "application/pdf";

    private final S3Client s3;
    private final String bucket;

    public S3StorageService(S3Client s3, @Value("${aws.s3.bucket}") String bucket) {
        this.s3 = s3;
        this.bucket = bucket;
    }

    public String getBucket() {
        return bucket;
    }

    // ---------- Operaciones genéricas por key ----------

    public boolean existeKey(String key) {
        try {
            s3.headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build());
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) return false;
            throw e;
        }
    }

    public void putPdf(String key, byte[] contenido) {
        s3.putObject(PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(key)
                        .contentType(CONTENT_TYPE_PDF)
                        .build(),
                RequestBody.fromBytes(contenido));
    }

    public byte[] getBytes(String key) {
        ResponseBytes<GetObjectResponse> obj = s3.getObjectAsBytes(
                GetObjectRequest.builder().bucket(bucket).key(key).build());
        return obj.asByteArray();
    }

    public void borrarKey(String key) {
        s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    }

    /** Lista los objetos del bucket bajo un prefijo (vacío = todo el bucket). */
    public List<ArchivoS3Response> listar(String prefijo) {
        List<ArchivoS3Response> archivos = new ArrayList<>();
        String token = null;
        do {
            ListObjectsV2Request.Builder req = ListObjectsV2Request.builder().bucket(bucket).continuationToken(token);
            if (prefijo != null && !prefijo.isBlank()) {
                req.prefix(prefijo);
            }
            ListObjectsV2Response r = s3.listObjectsV2(req.build());
            r.contents().forEach(o -> archivos.add(
                    new ArchivoS3Response(null, bucket, carpetaDe(o.key()), o.key(), o.size(), o.lastModified())));
            token = Boolean.TRUE.equals(r.isTruncated()) ? r.nextContinuationToken() : null;
        } while (token != null);
        return archivos;
    }

    public ArchivoS3Response infoKey(String key, String mensaje) {
        HeadObjectResponse h = s3.headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build());
        return new ArchivoS3Response(mensaje, bucket, carpetaDe(key), key, h.contentLength(), h.lastModified());
    }

    private static String carpetaDe(String key) {
        return key.contains("/") ? key.substring(0, key.lastIndexOf('/') + 1) : "";
    }

    // ---------- Resúmenes de compra (semana 2) ----------

    public String carpeta(Long numeroResumen) {
        return numeroResumen + "/";
    }

    public String key(Long numeroResumen) {
        return carpeta(numeroResumen) + ResumenPdfService.nombreArchivo(numeroResumen);
    }

    public boolean existe(Long numeroResumen) {
        return existeKey(key(numeroResumen));
    }

    /** Sube un resumen nuevo. Si ya existe, responde 409 (para reemplazar se usa actualizar). */
    public ArchivoS3Response subir(Long numeroResumen, byte[] contenido) {
        if (existe(numeroResumen)) {
            throw new ConflictException("El resumen N° " + numeroResumen
                    + " ya existe en S3. Usa PUT /api/resumenes/" + numeroResumen + "/s3 para modificarlo.");
        }
        putPdf(key(numeroResumen), contenido);
        return info(numeroResumen, "Resumen subido correctamente a S3");
    }

    /** Reemplaza el archivo existente, validando que exista. */
    public ArchivoS3Response actualizar(Long numeroResumen, byte[] contenido) {
        validarExiste(numeroResumen);
        putPdf(key(numeroResumen), contenido);
        return info(numeroResumen, "Resumen actualizado correctamente en S3");
    }

    public byte[] descargar(Long numeroResumen) {
        validarExiste(numeroResumen);
        return getBytes(key(numeroResumen));
    }

    /** Elimina el archivo y la carpeta del resumen (todos los objetos bajo el prefijo). */
    public void eliminar(Long numeroResumen) {
        validarExiste(numeroResumen);
        for (ArchivoS3Response o : listar(carpeta(numeroResumen))) {
            borrarKey(o.key());
        }
    }

    public List<ArchivoS3Response> listar() {
        return listar(null);
    }

    public ArchivoS3Response info(Long numeroResumen, String mensaje) {
        return infoKey(key(numeroResumen), mensaje);
    }

    private void validarExiste(Long numeroResumen) {
        if (!existe(numeroResumen)) {
            throw new NotFoundException("No existe el archivo del resumen N° " + numeroResumen
                    + " en el bucket " + bucket + " (key esperada: " + key(numeroResumen) + ")");
        }
    }
}
