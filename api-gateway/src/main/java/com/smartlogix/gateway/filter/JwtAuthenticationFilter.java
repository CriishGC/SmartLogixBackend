package com.smartlogix.gateway.filter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private static final Logger log =
            LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/auth/login",
            "/api/auth/register",
            "/actuator/health",
            "/actuator/info"
    );

    private static final List<String> NORMAL_USER_ROLES = List.of(
            "ROLE_USER",
            "USER",
            "ROLE_CLIENTE",
            "CLIENTE"
    );

    private final SecretKey signingKey;

    public JwtAuthenticationFilter(@Value("${jwt.secret}") String secret) {
        this.signingKey = Keys.hmacShaKeyFor(
                secret.getBytes(StandardCharsets.UTF_8)
        );
    }

    @Override
    public Mono<Void> filter(
            ServerWebExchange exchange,
            GatewayFilterChain chain
    ) {
        String path = exchange.getRequest().getURI().getPath();
        HttpMethod method = exchange.getRequest().getMethod();

        if (method == HttpMethod.OPTIONS || isPublicPath(path)) {
            return chain.filter(exchange);
        }

        String authHeader = exchange.getRequest()
                .getHeaders()
                .getFirst(HttpHeaders.AUTHORIZATION);

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            log.warn("Petición sin token JWT a ruta protegida: {}", path);

            return onUnauthorized(
                    exchange,
                    "Se requiere token de autenticación."
            );
        }

        String token = authHeader.substring(7);

        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String username = claims.getSubject();
            String role = claims.get("role", String.class);

            if (username == null || username.isBlank()
                    || role == null || role.isBlank()) {

                return onUnauthorized(
                        exchange,
                        "Token de autenticación incompleto."
                );
            }

            /*
             * La decisión se toma con el ROL DEL JWT.
             * Nunca con valores enviados desde el navegador.
             */
            if (!isAllowed(role, path, method)) {
                log.warn(
                        "Acceso denegado: usuario '{}' con rol '{}' intentó {} {}",
                        username,
                        role,
                        method,
                        path
                );

                return onForbidden(
                        exchange,
                        "No tienes permisos para realizar esta acción."
                );
            }

            log.info(
                    "Token válido para usuario '{}' con rol '{}' accediendo a {}",
                    username,
                    role,
                    path
            );

            ServerWebExchange mutatedExchange = exchange.mutate()
                    .request(request -> request
                            .headers(headers -> {
                                headers.remove("X-Auth-User");
                                headers.remove("X-Auth-Role");
                            })
                            .header("X-Auth-User", username)
                            .header("X-Auth-Role", role)
                    )
                    .build();

            return chain.filter(mutatedExchange);

        } catch (ExpiredJwtException e) {
            log.warn("Token expirado para ruta: {}", path);

            return onUnauthorized(
                    exchange,
                    "El token ha expirado. Inicia sesión nuevamente."
            );

        } catch (JwtException | IllegalArgumentException e) {
            log.warn(
                    "Token inválido para ruta {}: {}",
                    path,
                    e.getMessage()
            );

            return onUnauthorized(
                    exchange,
                    "Token de autenticación inválido."
            );
        }
    }

    /*
     * ADMIN y BODEGUERO se mantienen como están:
     * pueden utilizar todas las funciones actuales.
     *
     * ROLE_USER solo puede:
     * - ver inventario/catálogo;
     * - crear sus propios pedidos;
     * - consultar sus pedidos;
     * - usar puntos y beneficios.
     */
    private boolean isAllowed(
            String role,
            String path,
            HttpMethod method
    ) {
        if (!isNormalUser(role)) {
            return true;
        }

        /*
         * Puntos y beneficios del usuario.
         * GET /api/orders/points/me
         * GET /api/orders/points/benefits
         * POST/DELETE selección de beneficio.
         */
        if (path.startsWith("/api/orders/points")) {
            return true;
        }

        /*
         * Usuario puede mirar catálogo, pero no crear,
         * editar, borrar ni modificar inventario.
         */
        if (path.startsWith("/api/inventory")) {
            return method == HttpMethod.GET;
        }

        /*
         * Usuario puede:
         * GET  /api/orders      -> backend devuelve solo los suyos
         * GET  /api/orders/{id} -> backend verifica que sea dueño
         * POST /api/orders      -> backend valida que el dueño sea él
         *
         * No puede PUT, PATCH ni DELETE pedidos.
         */
        if (path.startsWith("/api/orders")) {
            return method == HttpMethod.GET
                    || method == HttpMethod.POST;
        }

        /*
         * Usuario no puede administrar envíos.
         */
        if (path.startsWith("/api/shipments")) {
            return method == HttpMethod.GET;
        }

        /*
         * Para cualquier ruta no considerada, se deniega
         * al usuario normal.
         */
        return false;
    }

    private boolean isNormalUser(String role) {
        return NORMAL_USER_ROLES.contains(
                role.trim().toUpperCase()
        );
    }

    private boolean isPublicPath(String path) {
        return PUBLIC_PATHS.stream()
                .anyMatch(publicPath ->
                        path.equals(publicPath)
                                || path.startsWith(publicPath + "/")
                );
    }

    private Mono<Void> onUnauthorized(
            ServerWebExchange exchange,
            String message
    ) {
        return writeError(
                exchange,
                HttpStatus.UNAUTHORIZED,
                "Unauthorized",
                message
        );
    }

    private Mono<Void> onForbidden(
            ServerWebExchange exchange,
            String message
    ) {
        return writeError(
                exchange,
                HttpStatus.FORBIDDEN,
                "Forbidden",
                message
        );
    }

    private Mono<Void> writeError(
            ServerWebExchange exchange,
            HttpStatus status,
            String error,
            String message
    ) {
        exchange.getResponse().setStatusCode(status);

        exchange.getResponse()
                .getHeaders()
                .setContentType(MediaType.APPLICATION_JSON);

        String body = String.format(
                "{\"timestamp\":\"%s\",\"status\":%d,\"error\":\"%s\",\"message\":\"%s\"}",
                java.time.LocalDateTime.now(),
                status.value(),
                error,
                message
        );

        org.springframework.core.io.buffer.DataBuffer buffer =
                exchange.getResponse()
                        .bufferFactory()
                        .wrap(body.getBytes(StandardCharsets.UTF_8));

        return exchange.getResponse()
                .writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return -1;
    }
}
