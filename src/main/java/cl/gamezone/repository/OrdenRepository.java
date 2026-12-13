package cl.gamezone.repository;

import cl.gamezone.model.Orden;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface OrdenRepository extends JpaRepository<Orden, Long> {
    List<Orden> findByUsuarioIdOrderByFechaDesc(Long usuarioId);
    List<Orden> findAllByOrderByFechaDesc();
}
