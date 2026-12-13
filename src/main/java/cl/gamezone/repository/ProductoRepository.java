package cl.gamezone.repository;

import cl.gamezone.model.Producto;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ProductoRepository extends JpaRepository<Producto, Long> {
    boolean existsByCodigo(String codigo);
    long countByCategoriaId(Long categoriaId);
    List<Producto> findByCategoriaId(Long categoriaId);
}
