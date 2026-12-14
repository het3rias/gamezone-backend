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
    private final PagoService pagos;
    private final org.springframework.context.ApplicationEventPublisher eventos;

    public OrdenService(OrdenRepository ordenes, ProductoRepository productos, UsuarioService usuarios, PagoService pagos,
                        org.springframework.context.ApplicationEventPublisher eventos) {
        this.eventos = eventos;
        this.ordenes = ordenes;
        this.productos = productos;
        this.usuarios = usuarios;
        this.pagos = pagos;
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

    /** Checkout con pago simulado: valida stock, procesa el pago, descuenta inventario y registra la orden con el precio vigente de cada producto. */
    @Transactional
    public OrdenResponse crear(OrdenRequest r, String correo) {
        Orden o = armar(r, usuarios.porCorreo(correo), EstadoOrden.PAGADA);
        // Pasarela de pago (simulada). Si es rechazada se lanza PagoRechazadoException y la transacción
        // completa se revierte: no se descuenta stock ni se registra la orden.
        PagoService.Resultado pago = pagos.procesar(r.pago(), o.getTotal());
        o.setMetodoPago(pago.metodo());
        o.setReferenciaPago(pago.referencia());
        OrdenResponse resp = OrdenResponse.de(ordenes.save(o));
        eventos.publishEvent(new CorreoEventos.CompraPagada(resp)); // boleta por correo (tras el commit)
        return resp;
    }

    /** Checkout con Webpay Plus: crea la orden PENDIENTE reservando el stock; se paga al volver de Webpay. */
    @Transactional
    public OrdenResponse crearPendienteWebpay(OrdenRequest r, String correo) {
        Orden o = armar(r, usuarios.porCorreo(correo), EstadoOrden.PENDIENTE);
        if (o.getTotal().signum() <= 0) throw new BadRequestException("El total de la compra debe ser mayor a cero para pagar con Webpay");
        o.setMetodoPago("WEBPAY PLUS");
        o = ordenes.save(o);
        o.setOrdenCompra("GZ-" + o.getId());
        o.setReferenciaPago(o.getOrdenCompra());
        return OrdenResponse.de(ordenes.save(o));
    }

    /** Valida productos y stock, descuenta el inventario y arma la orden (sin guardarla). */
    private Orden armar(OrdenRequest r, Usuario u, EstadoOrden estado) {
        // Agrupa líneas repetidas del mismo producto
        Map<Long, Integer> cantidades = new HashMap<>();
        r.items().forEach(i -> cantidades.merge(i.productoId(), i.cantidad(), Integer::sum));

        Orden o = new Orden();
        o.setUsuario(u);
        o.setDireccion(r.direccion().trim());
        o.setRegion(r.region());
        o.setComuna(r.comuna());
        o.setEstado(estado);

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
        return o;
    }

    // ---------- Flujo de pago con Webpay ----------

    /** Guarda el token que entregó Transbank. */
    @Transactional
    public void registrarToken(Long id, String token) {
        Orden o = buscar(id);
        o.setTokenWebpay(token);
        ordenes.save(o);
    }

    /** El banco aprobó el pago: la orden queda PAGADA. */
    @Transactional
    public OrdenResponse marcarPagada(Long id, String codigoAutorizacion) {
        Orden o = buscar(id);
        o.setEstado(EstadoOrden.PAGADA);
        o.setCodigoAutorizacion(codigoAutorizacion);
        OrdenResponse resp = OrdenResponse.de(ordenes.save(o));
        eventos.publishEvent(new CorreoEventos.CompraPagada(resp)); // boleta por correo (tras el commit)
        return resp;
    }

    /**
     * El pago falló, se canceló o venció: la orden pasa a RECHAZADA o EXPIRADA y se DEVUELVE el stock reservado.
     * Solo actúa si sigue PENDIENTE, así llamarlo dos veces no devuelve el stock dos veces.
     */
    @Transactional
    public OrdenResponse marcarFallida(Long id, EstadoOrden estadoFinal) {
        Orden o = buscar(id);
        if (o.getEstado() != EstadoOrden.PENDIENTE) return OrdenResponse.de(o);
        o.getDetalles().forEach(d -> {
            d.getProducto().setStock(d.getProducto().getStock() + d.getCantidad());
            productos.save(d.getProducto());
        });
        o.setEstado(estadoFinal);
        return OrdenResponse.de(ordenes.save(o));
    }

    /** Busca una orden por el token de Webpay (resumen de compra exitosa o fallida). */
    @Transactional(readOnly = true)
    public OrdenResponse obtenerPorToken(String token) {
        return ordenes.findByTokenWebpay(token).map(OrdenResponse::de).orElseThrow(() -> new NotFoundException("Pago no encontrado"));
    }

    /** Expira las órdenes Webpay que llevan más de N minutos PENDIENTES y devuelve su stock. */
    @Transactional
    public int expirarPendientes(java.time.LocalDateTime limite) {
        var lista = ordenes.findByEstadoAndFechaBefore(EstadoOrden.PENDIENTE, limite).stream().filter(o -> o.getOrdenCompra() != null).toList();
        lista.forEach(o -> marcarFallida(o.getId(), EstadoOrden.EXPIRADA));
        return lista.size();
    }

    private Orden buscar(Long id) {
        return ordenes.findById(id).orElseThrow(() -> new NotFoundException("Orden no encontrada"));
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
