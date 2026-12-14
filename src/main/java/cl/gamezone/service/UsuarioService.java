package cl.gamezone.service;

import cl.gamezone.dto.Dtos.*;
import cl.gamezone.exception.ApiExceptions.*;
import cl.gamezone.model.Rol;
import cl.gamezone.model.Usuario;
import cl.gamezone.repository.OrdenRepository;
import cl.gamezone.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UsuarioService {
    private final UsuarioRepository repo;
    private final OrdenRepository ordenes;
    private final PasswordEncoder encoder;
    private final org.springframework.context.ApplicationEventPublisher eventos;

    public UsuarioService(UsuarioRepository repo, OrdenRepository ordenes, PasswordEncoder encoder, org.springframework.context.ApplicationEventPublisher eventos) {
        this.eventos = eventos;
        this.repo = repo;
        this.ordenes = ordenes;
        this.encoder = encoder;
    }

    public List<UsuarioResponse> listar() {
        return repo.findAll().stream().map(UsuarioResponse::de).toList();
    }

    public UsuarioResponse obtener(Long id) {
        return UsuarioResponse.de(buscar(id));
    }

    public Usuario buscar(Long id) {
        return repo.findById(id).orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
    }

    public Usuario porCorreo(String correo) {
        return repo.findByCorreoIgnoreCase(correo).orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
    }

    @Transactional
    public Usuario registrar(RegistroRequest r) {
        UsuarioRequest req = new UsuarioRequest(r.run(), r.nombre(), r.apellidos(), r.correo(), r.password(),
                r.fechaNacimiento(), Rol.CLIENTE, r.region(), r.comuna(), r.direccion());
        Usuario nuevo = crear(req);
        eventos.publishEvent(new CorreoEventos.UsuarioRegistrado(nuevo.getNombre(), nuevo.getCorreo()));
        return nuevo;
    }

    /** Crea un CLIENTE a partir de una cuenta de Google. RUN y dirección quedan por completar. */
    @Transactional
    public Usuario crearDesdeGoogle(GoogleTokenVerifier.GoogleInfo info) {
        Usuario u = new Usuario();
        String run;
        do {
            run = "G" + String.format("%08d", java.util.concurrent.ThreadLocalRandom.current().nextInt(100_000_000));
        } while (repo.existsByRun(run));
        u.setRun(run);
        u.setNombre(info.nombre().length() > 50 ? info.nombre().substring(0, 50) : info.nombre());
        u.setApellidos(info.apellidos().length() > 100 ? info.apellidos().substring(0, 100) : info.apellidos());
        u.setCorreo(info.correo().toLowerCase());
        u.setPassword(encoder.encode(java.util.UUID.randomUUID().toString()));
        u.setRol(Rol.CLIENTE);
        u.setRegion("Región Metropolitana de Santiago");
        u.setComuna("Santiago");
        u.setDireccion("Por completar");
        u = repo.save(u);
        eventos.publishEvent(new CorreoEventos.UsuarioRegistrado(u.getNombre(), u.getCorreo()));
        return u;
    }

    @Transactional
    public Usuario crear(UsuarioRequest r) {
        if (r.password() == null || r.password().isBlank()) throw new BadRequestException("La contraseña es obligatoria");
        validarUnicos(r, null);
        Usuario u = new Usuario();
        aplicar(u, r);
        u.setPassword(encoder.encode(r.password()));
        return repo.save(u);
    }

    @Transactional
    public Usuario actualizar(Long id, UsuarioRequest r) {
        Usuario u = buscar(id);
        validarUnicos(r, u);
        aplicar(u, r);
        if (r.password() != null && !r.password().isBlank()) u.setPassword(encoder.encode(r.password()));
        return repo.save(u);
    }

    @Transactional
    public Usuario actualizarPerfil(String correo, PerfilRequest r) {
        Usuario u = porCorreo(correo);
        u.setNombre(r.nombre().trim());
        u.setApellidos(r.apellidos().trim());
        u.setFechaNacimiento(r.fechaNacimiento());
        u.setRegion(r.region());
        u.setComuna(r.comuna());
        u.setDireccion(r.direccion().trim());
        if (r.password() != null && !r.password().isBlank()) u.setPassword(encoder.encode(r.password()));
        return repo.save(u);
    }

    @Transactional
    public void eliminar(Long id, String correoSolicitante) {
        Usuario u = buscar(id);
        if (u.getCorreo().equalsIgnoreCase(correoSolicitante)) throw new ConflictException("No puedes eliminar tu propio usuario");
        if (!ordenes.findByUsuarioIdOrderByFechaDesc(id).isEmpty())
            throw new ConflictException("No se puede eliminar un usuario con órdenes asociadas");
        repo.delete(u);
    }

    private void validarUnicos(UsuarioRequest r, Usuario actual) {
        if (!RunUtil.esValido(r.run())) throw new BadRequestException("El RUN ingresado no es válido");
        String run = r.run().toUpperCase();
        if ((actual == null || !actual.getRun().equals(run)) && repo.existsByRun(run))
            throw new ConflictException("Ya existe un usuario con ese RUN");
        if ((actual == null || !actual.getCorreo().equalsIgnoreCase(r.correo())) && repo.existsByCorreoIgnoreCase(r.correo()))
            throw new ConflictException("Ya existe un usuario con ese correo");
    }

    private void aplicar(Usuario u, UsuarioRequest r) {
        u.setRun(r.run().toUpperCase());
        u.setNombre(r.nombre().trim());
        u.setApellidos(r.apellidos().trim());
        u.setCorreo(r.correo().trim().toLowerCase());
        u.setFechaNacimiento(r.fechaNacimiento());
        u.setRol(r.rol());
        u.setRegion(r.region());
        u.setComuna(r.comuna());
        u.setDireccion(r.direccion().trim());
    }
}
