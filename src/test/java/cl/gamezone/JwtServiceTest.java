package cl.gamezone;

import cl.gamezone.model.Rol;
import cl.gamezone.model.Usuario;
import cl.gamezone.security.JwtService;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {
    private static final String SECRETO = "una-clave-secreta-de-prueba-suficientemente-larga-123456";
    private final JwtService jwt = new JwtService(SECRETO, 30, 7);

    private Usuario usuario() {
        Usuario u = new Usuario();
        u.setCorreo("ana@duoc.cl");
        u.setRol(Rol.VENDEDOR);
        return u;
    }

    @Test void generaYValidaAccessToken() {
        var claims = jwt.validar(jwt.generarAccessToken(usuario()), JwtService.TIPO_ACCESS);
        assertEquals("ana@duoc.cl", claims.getSubject());
        assertEquals("VENDEDOR", claims.get("rol", String.class));
    }

    @Test void refreshTokenNoSirveComoAccessToken() {
        String refresh = jwt.generarRefreshToken(usuario());
        assertThrows(JwtException.class, () -> jwt.validar(refresh, JwtService.TIPO_ACCESS));
        assertEquals("ana@duoc.cl", jwt.validar(refresh, JwtService.TIPO_REFRESH).getSubject());
    }

    @Test void rechazaTokenManipulado() {
        String token = jwt.generarAccessToken(usuario());
        assertThrows(JwtException.class, () -> jwt.validar(token.substring(0, token.length() - 3) + "abc", JwtService.TIPO_ACCESS));
    }

    @Test void rechazaTokenFirmadoConOtraClave() {
        String ajeno = new JwtService("otra-clave-totalmente-distinta-para-firmar-tokens-9999", 30, 7).generarAccessToken(usuario());
        assertThrows(JwtException.class, () -> jwt.validar(ajeno, JwtService.TIPO_ACCESS));
    }

    @Test void rechazaTokenExpirado() {
        String expirado = new JwtService(SECRETO, -1, 7).generarAccessToken(usuario());
        assertThrows(JwtException.class, () -> jwt.validar(expirado, JwtService.TIPO_ACCESS));
    }
}
