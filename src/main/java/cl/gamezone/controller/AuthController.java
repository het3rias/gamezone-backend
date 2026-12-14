package cl.gamezone.controller;

import cl.gamezone.dto.Dtos.*;
import cl.gamezone.service.AuthService;
import cl.gamezone.service.UsuarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticación", description = "Login, registro, renovación de token y perfil propio")
public class AuthController {
    private final AuthService auth;
    private final UsuarioService usuarios;

    public AuthController(AuthService auth, UsuarioService usuarios) {
        this.auth = auth;
        this.usuarios = usuarios;
    }

    @PostMapping("/login")
    @Operation(summary = "Iniciar sesión", description = "Devuelve access token y refresh token JWT.")
    public AuthResponse login(@Valid @RequestBody LoginRequest r) {
        return auth.login(r);
    }

    @PostMapping("/registro")
    @Operation(summary = "Registrar un cliente", description = "Crea una cuenta con rol CLIENTE y abre sesión.")
    public ResponseEntity<AuthResponse> registro(@Valid @RequestBody RegistroRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(auth.registro(r));
    }

    @PostMapping("/google")
    @Operation(summary = "Iniciar sesión con Google", description = "Recibe el ID token de Google Identity Services, lo valida y entrega los tokens JWT de GameZone. Crea la cuenta CLIENTE si no existe.")
    public AuthResponse google(@Valid @RequestBody GoogleRequest r) {
        return auth.loginGoogle(r.credential());
    }

    @PostMapping("/refresh")
    @Operation(summary = "Renovar tokens", description = "Recibe un refresh token válido y entrega un nuevo par de tokens.")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest r) {
        return auth.refrescar(r.refreshToken());
    }

    @GetMapping("/me")
    @Operation(summary = "Usuario autenticado")
    public UsuarioResponse me(Authentication a) {
        return UsuarioResponse.de(usuarios.porCorreo(a.getName()));
    }

    @PutMapping("/me")
    @Operation(summary = "Actualizar mi perfil")
    public UsuarioResponse actualizarPerfil(Authentication a, @Valid @RequestBody PerfilRequest r) {
        return UsuarioResponse.de(usuarios.actualizarPerfil(a.getName(), r));
    }
}
