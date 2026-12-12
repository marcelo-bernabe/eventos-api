package cl.duoc.eventos.config;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Set;

/**
 * Semana 6: todos los endpoints exigen un token JWT válido emitido por Azure AD (Microsoft Entra ID).
 * Se valida la firma (claves públicas del tenant), la expiración, el emisor (tenant) y la audiencia (la app registrada).
 * Además, cada endpoint exige uno de los 2 App Roles (ver filterChain).
 * Solo /actuator/health queda público, porque lo usa el pipeline para verificar el despliegue.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String LOGIN = "https://login.microsoftonline.com/";

    /**
     * Semana 8: autorización con 2 App Roles de Azure AD (claim "roles" del token):
     *  - rol de descarga: solo los endpoints para descargar tickets.
     *  - rol de administración: todo el resto de los endpoints.
     */
    @Bean
    SecurityFilterChain filterChain(HttpSecurity http,
                                    @Value("${azure.rol-descarga}") String rolDescarga,
                                    @Value("${azure.rol-admin}") String rolAdmin) throws Exception {
        BearerTokenAuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();
        http.csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/tickets/descargar", "/api/tickets/*/descargar")
                            .hasAuthority("ROLE_" + rolDescarga)
                        .anyRequest().hasAuthority("ROLE_" + rolAdmin))
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint((req, res, ex) -> {
                            bearer.commence(req, res, ex); // agrega el header WWW-Authenticate y el 401
                            json(res, HttpServletResponse.SC_UNAUTHORIZED, "Token JWT ausente o inválido: " + ex.getMessage());
                        })
                        .accessDeniedHandler((req, res, ex) ->
                                json(res, HttpServletResponse.SC_FORBIDDEN, "El token no tiene el rol requerido para "
                                        + req.getMethod() + " " + req.getRequestURI()
                                        + " (descarga de tickets: " + rolDescarga + "; resto de endpoints: " + rolAdmin + ")")));
        return http.build();
    }

    /** Decodifica y valida los tokens de Azure AD (v2.0 y v1.0) del tenant configurado. */
    @Bean
    JwtDecoder jwtDecoder(@Value("${azure.tenant-id:}") String tenantId, @Value("${azure.client-id:}") String clientId) {
        if (tenantId.isBlank() || clientId.isBlank()) {
            throw new IllegalStateException("Configura AZURE_TENANT_ID y AZURE_CLIENT_ID (app registrada en Azure AD)");
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withJwkSetUri(LOGIN + tenantId + "/discovery/v2.0/keys")
                .build();

        Set<String> emisores = Set.of(LOGIN + tenantId + "/v2.0", "https://sts.windows.net/" + tenantId + "/");
        Set<String> audiencias = Set.of(clientId, "api://" + clientId);

        OAuth2TokenValidator<Jwt> emisor = jwt -> emisores.contains(jwt.getClaimAsString(JwtClaimNames.ISS))
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Emisor (iss) no permitido", null));
        OAuth2TokenValidator<Jwt> audiencia = jwt -> jwt.getAudience() != null && jwt.getAudience().stream().anyMatch(audiencias::contains)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Audiencia (aud) no permitida", null));

        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(), emisor, audiencia));
        return decoder;
    }

    /** Convierte los scopes (scp) en SCOPE_x y los App Roles (roles) en ROLE_x. */
    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter scopes = new JwtGrantedAuthoritiesConverter();
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Collection<GrantedAuthority> authorities = new ArrayList<>(scopes.convert(jwt));
            authorities.addAll(roles.convert(jwt));
            return authorities;
        });
        return converter;
    }

    private static void json(HttpServletResponse res, int status, String mensaje) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json;charset=UTF-8");
        res.getWriter().write("{\"timestamp\":\"" + Instant.now() + "\",\"status\":" + status
                + ",\"mensaje\":\"" + mensaje.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}");
    }
}
