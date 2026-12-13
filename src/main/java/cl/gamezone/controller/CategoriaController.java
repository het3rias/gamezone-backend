package cl.gamezone.controller;

import cl.gamezone.dto.Dtos.CategoriaRequest;
import cl.gamezone.model.Categoria;
import cl.gamezone.service.CatalogoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/categorias")
@Tag(name = "Categorías", description = "Categorías de productos (lectura pública, escritura solo ADMIN)")
public class CategoriaController {
    private final CatalogoService catalogo;

    public CategoriaController(CatalogoService catalogo) {
        this.catalogo = catalogo;
    }

    @GetMapping
    @Operation(summary = "Listar categorías")
    public List<Categoria> listar() {
        return catalogo.listarCategorias();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtener una categoría")
    public Categoria obtener(@PathVariable Long id) {
        return catalogo.obtenerCategoria(id);
    }

    @PostMapping
    @Operation(summary = "Crear categoría (ADMIN)")
    public ResponseEntity<Categoria> crear(@Valid @RequestBody CategoriaRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogo.crearCategoria(r));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Actualizar categoría (ADMIN)")
    public Categoria actualizar(@PathVariable Long id, @Valid @RequestBody CategoriaRequest r) {
        return catalogo.actualizarCategoria(id, r);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Eliminar categoría (ADMIN)")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        catalogo.eliminarCategoria(id);
        return ResponseEntity.noContent().build();
    }
}
