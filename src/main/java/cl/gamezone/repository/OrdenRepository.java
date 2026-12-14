package cl.gamezone.repository;

import cl.gamezone.model.Orden;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface OrdenRepository extends JpaRepository<Orden, Long> {
    List<Orden> findByUsuarioIdOrderByFechaDesc(Long usuarioId);
    List<Orden> findAllByOrderByFechaDesc();
    // Para encontrar la orden a partir del token de Webpay
    Optional<Orden> findByTokenWebpay(String tokenWebpay);
    // Órdenes en un estado dado creadas antes de cierta fecha (para expirar las pendientes de Webpay)
    List<Orden> findByEstadoAndFechaBefore(cl.gamezone.model.EstadoOrden estado, LocalDateTime limite);
}
