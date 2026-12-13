package cl.gamezone.service;

import cl.gamezone.dto.Dtos.*;
import cl.gamezone.exception.ApiExceptions.*;
import cl.gamezone.model.Categoria;
import cl.gamezone.model.Producto;
import cl.gamezone.repository.CategoriaRepository;
import cl.gamezone.repository.ProductoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CatalogoService {
    private final ProductoRepository productos;
    private final CategoriaRepository categorias;

    public CatalogoService(ProductoRepository productos, CategoriaRepository categorias) {
        this.productos = productos;
        this.categorias = categorias;
    }

    // ----- categorías -----
    public List<Categoria> listarCategorias() {
        return categorias.findAll();
    }

    public Categoria obtenerCategoria(Long id) {
        return categorias.findById(id).orElseThrow(() -> new NotFoundException("Categoría no encontrada"));
    }

    @Transactional
    public Categoria crearCategoria(CategoriaRequest r) {
        if (categorias.existsByNombreIgnoreCase(r.nombre().trim())) throw new ConflictException("Ya existe una categoría con ese nombre");
        return categorias.save(new Categoria(r.nombre().trim()));
    }

    @Transactional
    public Categoria actualizarCategoria(Long id, CategoriaRequest r) {
        Categoria c = obtenerCategoria(id);
        if (!c.getNombre().equalsIgnoreCase(r.nombre().trim()) && categorias.existsByNombreIgnoreCase(r.nombre().trim()))
            throw new ConflictException("Ya existe una categoría con ese nombre");
        c.setNombre(r.nombre().trim());
        return categorias.save(c);
    }

    @Transactional
    public void eliminarCategoria(Long id) {
        Categoria c = obtenerCategoria(id);
        if (productos.countByCategoriaId(id) > 0) throw new ConflictException("No se puede eliminar una categoría con productos asociados");
        categorias.delete(c);
    }

    // ----- productos -----
    public List<Producto> listarProductos() {
        return productos.findAll();
    }

    public Producto obtenerProducto(Long id) {
        return productos.findById(id).orElseThrow(() -> new NotFoundException("Producto no encontrado"));
    }

    @Transactional
    public Producto crearProducto(ProductoRequest r) {
        if (productos.existsByCodigo(r.codigo().trim())) throw new ConflictException("Ya existe un producto con ese código");
        Producto p = new Producto();
        aplicar(p, r);
        return productos.save(p);
    }

    @Transactional
    public Producto actualizarProducto(Long id, ProductoRequest r) {
        Producto p = obtenerProducto(id);
        if (!p.getCodigo().equals(r.codigo().trim()) && productos.existsByCodigo(r.codigo().trim()))
            throw new ConflictException("Ya existe un producto con ese código");
        aplicar(p, r);
        return productos.save(p);
    }

    @Transactional
    public void eliminarProducto(Long id) {
        Producto p = obtenerProducto(id);
        try {
            productos.delete(p);
            productos.flush();
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new ConflictException("No se puede eliminar un producto que ya fue vendido");
        }
    }

    private void aplicar(Producto p, ProductoRequest r) {
        if (r.precioOferta() != null && r.precioOferta().compareTo(r.precio()) >= 0)
            throw new BadRequestException("El precio de oferta debe ser menor al precio normal");
        p.setCodigo(r.codigo().trim());
        p.setNombre(r.nombre().trim());
        p.setDescripcion(r.descripcion() == null || r.descripcion().isBlank() ? null : r.descripcion().trim());
        p.setPrecio(r.precio());
        p.setPrecioOferta(r.precioOferta());
        p.setStock(r.stock());
        p.setStockCritico(r.stockCritico());
        p.setImagen(r.imagen() == null || r.imagen().isBlank() ? null : r.imagen().trim());
        p.setCategoria(obtenerCategoria(r.categoriaId()));
    }
}
