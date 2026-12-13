package cl.gamezone.security;

import cl.gamezone.model.Usuario;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/** Genera y verifica tokens JWT firmados con HS256 (access token y refresh token). */
@Service
public class JwtService {
    public static final String TIPO_ACCESS = "access";
    public static final String TIPO_REFRESH = "refresh";

    private final SecretKey clave;
    private final Duration accessDuracion;
    private final Duration refreshDuracion;

    public JwtService(@Value("${app.jwt.secret}") String secreto,
                      @Value("${app.jwt.access-minutes}") long accessMinutos,
                      @Value("${app.jwt.refresh-days}") long refreshDias) {
        this.clave = Keys.hmacShaKeyFor(secreto.getBytes(StandardCharsets.UTF_8));
        this.accessDuracion = Duration.ofMinutes(accessMinutos);
        this.refreshDuracion = Duration.ofDays(refreshDias);
    }

    public String generarAccessToken(Usuario u) {
        return generar(u, TIPO_ACCESS, accessDuracion);
    }

    public String generarRefreshToken(Usuario u) {
        return generar(u, TIPO_REFRESH, refreshDuracion);
    }

    private String generar(Usuario u, String tipo, Duration duracion) {
        Instant ahora = Instant.now();
        return Jwts.builder()
                .subject(u.getCorreo())
                .claim("rol", u.getRol().name())
                .claim("tipo", tipo)
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(ahora.plus(duracion)))
                .signWith(clave)
                .compact();
    }

    /** Devuelve los claims si el token es válido (firma y expiración) y del tipo esperado; si no, lanza JwtException. */
    public Claims validar(String token, String tipoEsperado) {
        Claims claims = Jwts.parser().verifyWith(clave).build().parseSignedClaims(token).getPayload();
        if (!tipoEsperado.equals(claims.get("tipo", String.class))) {
            throw new JwtException("Tipo de token inválido");
        }
        return claims;
    }
}
