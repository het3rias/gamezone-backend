package cl.gamezone.service;

import cl.gamezone.dto.Dtos.ContactoRequest;
import cl.gamezone.model.MensajeContacto;
import cl.gamezone.repository.MensajeContactoRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ContactoService {
    private final MensajeContactoRepository repo;

    public ContactoService(MensajeContactoRepository repo) {
        this.repo = repo;
    }

    public MensajeContacto guardar(ContactoRequest r) {
        MensajeContacto m = new MensajeContacto();
        m.setNombre(r.nombre().trim());
        m.setCorreo(r.correo() == null ? "" : r.correo().trim());
        m.setComentario(r.comentario().trim());
        return repo.save(m);
    }

    public List<MensajeContacto> listar() {
        return repo.findAll();
    }
}
