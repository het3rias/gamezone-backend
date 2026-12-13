package cl.gamezone.service;

import cl.gamezone.dto.Dtos.*;
import cl.gamezone.exception.ApiExceptions.*;
import cl.gamezone.model.*;
import cl.gamezone.repository.OrdenRepository;
import cl.gamezone.repository.ProductoRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class OrdenService {
    private final OrdenRepository ordenes;
    private final ProductoRepository productos;
    private final UsuarioService usuarios;

    public OrdenService(OrdenRepository ordenes, ProductoRepository productos, UsuarioService usuarios) {
        this.ordenes = ordenes;
        this.productos = productos;
        this.usuarios = usuarios;
    }

    /** ADMIN y VENDEDOR ven todas las órdenes; el CLIENTE solo las suyas. */
    @Transactional(readOnly = true)
    public List<OrdenResponse> listar(String correo) {
        Usuario u = usuarios.porCorreo(correo);
        List<Orden> lista = u.getRol() == Rol.CLIENTE ? ordenes.findByUsuarioIdOrderByFechaDesc(u.getId()) : ordenes.findAllByOrderByFechaDesc();
        return lista.stream().map(OrdenResponse::de).toList();
    }

    @Transactional(readOnly = true)
    public OrdenResponse obtener(Long id, String correo) {
        Orden o = ordenes.findById(id).orElseThrow(() -> new NotFoundException("Orden no encontrada"));
        Usuario u = usuarios.porCorreo(correo);
        if (u.getRol() == Rol.CLIENTE && !o.getUsuario().getId().equals(u.getId()))
            throw new AccessDeniedException("La orden pertenece a otro usuario");
        return OrdenResponse.de(o);
    }

    /** Checkout: valida stock, descuenta inventario y registra la orden con el precio vigente de cada producto. */
    @Transactional
    public OrdenResponse crear(OrdenRequest r, String correo) {
        Usuario u = usuarios.porCorreo(correo);
        // Agrupa líneas repetidas del mismo producto
        Map<Long, Integer> cantidades = new HashMap<>();
        r.items().forEach(i -> cantidades.merge(i.productoId(), i.cantidad(), Integer::sum));

        Orden o = new Orden();
        o.setUsuario(u);
        o.setDireccion(r.direccion().trim());
        o.setRegion(r.region());
        o.setComuna(r.comuna());
        o.setEstado(EstadoOrden.PAGADA);

        BigDecimal total = BigDecimal.ZERO;
        for (var e : cantidades.entrySet()) {
            Producto p = productos.findById(e.getKey()).orElseThrow(() -> new NotFoundException("Producto " + e.getKey() + " no existe"));
            if (p.getStock() < e.getValue())
                throw new ConflictException("Stock insuficiente para " + p.getNombre() + " (disponible: " + p.getStock() + ")");
            p.setStock(p.getStock() - e.getValue());
            productos.save(p);
            DetalleOrden d = new DetalleOrden();
            d.setOrden(o);
            d.setProducto(p);
            d.setCantidad(e.getValue());
            d.setPrecioUnitario(p.precioFinal());
            o.getDetalles().add(d);
            total = total.add(d.subtotal());
        }
        o.setTotal(total);
        return OrdenResponse.de(ordenes.save(o));
    }

    /** Cambia el estado. Si se cancela una orden, se devuelve el stock. */
    @Transactional
    public OrdenResponse cambiarEstado(Long id, EstadoOrden nuevo) {
        Orden o = ordenes.findById(id).orElseThrow(() -> new NotFoundException("Orden no encontrada"));
        if (o.getEstado() == EstadoOrden.CANCELADA) throw new ConflictException("La orden ya está cancelada");
        if (nuevo == EstadoOrden.CANCELADA) {
            o.getDetalles().forEach(d -> {
                d.getProducto().setStock(d.getProducto().getStock() + d.getCantidad());
                productos.save(d.getProducto());
            });
        }
        o.setEstado(nuevo);
        return OrdenResponse.de(ordenes.save(o));
    }
}
