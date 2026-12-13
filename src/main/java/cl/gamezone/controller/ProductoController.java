package cl.gamezone.controller;

import cl.gamezone.dto.Dtos.ProductoRequest;
import cl.gamezone.model.Producto;
import cl.gamezone.service.CatalogoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/productos")
@Tag(name = "Productos", description = "Catálogo de videojuegos (lectura pública, escritura solo ADMIN)")
public class ProductoController {
    private final CatalogoService catalogo;

    public ProductoController(CatalogoService catalogo) {
        this.catalogo = catalogo;
    }

    @GetMapping
    @Operation(summary = "Listar productos")
    public List<Producto> listar() {
        return catalogo.listarProductos();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtener un producto")
    public Producto obtener(@PathVariable Long id) {
        return catalogo.obtenerProducto(id);
    }

    @PostMapping
    @Operation(summary = "Crear producto (ADMIN)")
    public ResponseEntity<Producto> crear(@Valid @RequestBody ProductoRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogo.crearProducto(r));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Actualizar producto (ADMIN)")
    public Producto actualizar(@PathVariable Long id, @Valid @RequestBody ProductoRequest r) {
        return catalogo.actualizarProducto(id, r);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Eliminar producto (ADMIN)")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        catalogo.eliminarProducto(id);
        return ResponseEntity.noContent().build();
    }
}
