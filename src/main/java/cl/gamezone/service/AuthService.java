package cl.gamezone.service;

import cl.gamezone.dto.Dtos.*;
import cl.gamezone.exception.ApiExceptions.*;
import cl.gamezone.model.Usuario;
import cl.gamezone.repository.UsuarioRepository;
import cl.gamezone.security.JwtService;
import io.jsonwebtoken.JwtException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final UsuarioRepository usuarios;
    private final UsuarioService usuarioService;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final GoogleTokenVerifier google;

    public AuthService(UsuarioRepository usuarios, UsuarioService usuarioService, PasswordEncoder encoder, JwtService jwt,
                       GoogleTokenVerifier google) {
        this.google = google;
        this.usuarios = usuarios;
        this.usuarioService = usuarioService;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    public AuthResponse login(LoginRequest r) {
        Usuario u = usuarios.findByCorreoIgnoreCase(r.correo().trim())
                .filter(x -> encoder.matches(r.password(), x.getPassword()))
                .orElseThrow(() -> new BadCredentialsException("Credenciales inválidas"));
        return respuesta(u);
    }

    public AuthResponse registro(RegistroRequest r) {
        return respuesta(usuarioService.registrar(r));
    }

    /**
     * Inicio de sesión con Google: valida el ID token y entra a la cuenta con ese correo.
     * Si no existe, se crea un CLIENTE con datos por completar (RUN y dirección se piden en el checkout/perfil).
     */
    public AuthResponse loginGoogle(String credential) {
        var info = google.verificar(credential);
        if (!info.correo().matches(cl.gamezone.dto.Dtos.REGEX_CORREO))
            throw new BadRequestException(cl.gamezone.dto.Dtos.MSG_CORREO);
        Usuario u = usuarios.findByCorreoIgnoreCase(info.correo()).orElseGet(() -> usuarioService.crearDesdeGoogle(info));
        return respuesta(u);
    }

    /** Renueva la sesión: valida el refresh token y emite un nuevo par de tokens. */
    public AuthResponse refrescar(String refreshToken) {
        try {
            var claims = jwt.validar(refreshToken, JwtService.TIPO_REFRESH);
            Usuario u = usuarios.findByCorreoIgnoreCase(claims.getSubject())
                    .orElseThrow(() -> new BadCredentialsException("Usuario inexistente"));
            return respuesta(u);
        } catch (JwtException | IllegalArgumentException e) {
            throw new BadCredentialsException("Refresh token inválido o expirado");
        }
    }

    private AuthResponse respuesta(Usuario u) {
        return new AuthResponse(jwt.generarAccessToken(u), jwt.generarRefreshToken(u), UsuarioResponse.de(u));
    }
}
