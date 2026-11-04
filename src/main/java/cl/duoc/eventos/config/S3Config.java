package cl.duoc.eventos.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;

import java.net.URI;

@Configuration
public class S3Config {

    /**
     * Las credenciales se toman con la cadena por defecto de AWS:
     *  1) Variables de entorno AWS_ACCESS_KEY_ID / AWS_SECRET_ACCESS_KEY / AWS_SESSION_TOKEN
     *     (AWS Academy entrega credenciales temporales con session token).
     *  2) Archivo ~/.aws/credentials
     *  3) Rol IAM de la instancia EC2 (p. ej. LabInstanceProfile en AWS Academy).
     */
    @Bean
    public S3Client s3Client(@Value("${aws.region}") String region,
                             @Value("${aws.s3.endpoint:}") String endpoint) {
        S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(DefaultCredentialsProvider.create());
        // Endpoint opcional: solo para pruebas locales con un S3 simulado (LocalStack/MinIO).
        if (endpoint != null && !endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint)).forcePathStyle(true);
        }
        return builder.build();
    }
}
