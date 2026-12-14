package cl.gamezone.service;

import cl.gamezone.dto.Dtos.*;
import cl.gamezone.exception.ApiExceptions.*;
import cl.gamezone.model.EstadoOrden;
import cl.transbank.webpay.webpayplus.WebpayPlus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Flujo de pago con Webpay Plus (ambiente de integración de Transbank). */
@Service
public class PagoWebpayService {
    private static final Logger log = LoggerFactory.getLogger(PagoWebpayService.class);

    private final OrdenService ordenes;
    private final WebpayPlus.Transaction transaction;
    private final String backendUrl;
    private final String frontendUrl;

    public PagoWebpayService(OrdenService ordenes, WebpayPlus.Transaction transaction,
                             @Value("${app.backend.url}") String backendUrl, @Value("${app.frontend.url}") String frontendUrl) {
        this.ordenes = ordenes;
        this.transaction = transaction;
        this.backendUrl = backendUrl;
        this.frontendUrl = frontendUrl;
    }

    /** PASO 1: crea la orden PENDIENTE (con stock reservado) y la transacción en Webpay. */
    public IniciarPagoResponse iniciar(OrdenRequest request, String correo) {
        OrdenResponse orden = ordenes.crearPendienteWebpay(request, correo);
        String ordenCompra = orden.ordenCompra();
        try {
            // Webpay recibe: orden de compra, id de sesión, monto en pesos y la URL de retorno.
            var respuesta = transaction.create(ordenCompra, "SES-" + orden.id(),
                    orden.total().setScale(0, RoundingMode.HALF_UP).doubleValue(),
                    backendUrl + "/api/v1/pagos/webpay/retorno");
            ordenes.registrarToken(orden.id(), respuesta.getToken());
            return new IniciarPagoResponse(orden.id(), respuesta.getUrl(), respuesta.getToken());
        } catch (Exception e) {
            // Si Transbank no responde, se libera el stock reservado y se avisa al cliente.
            log.error("No se pudo crear la transacción Webpay de la orden {}: {}", orden.id(), e.getMessage());
            ordenes.marcarFallida(orden.id(), EstadoOrden.RECHAZADA);
            throw new ConflictException("No se pudo iniciar el pago con Webpay. Intenta nuevamente.");
        }
    }

    /**
     * PASO 2: Webpay devolvió al cliente. Según los parámetros se confirma o se cancela el pago.
     * Devuelve la URL del frontend a la que hay que redirigir al cliente.
     */
    public String procesarRetorno(String tokenWs, String tbkToken, String tbkOrdenCompra) {
        try {
            // Caso normal: el cliente completó el formulario de pago.
            if (tokenWs != null && !tokenWs.isBlank()) return confirmarPago(tokenWs);
            // El cliente pulsó "anular compra" en Webpay: llega TBK_TOKEN.
            if (tbkToken != null && !tbkToken.isBlank()) {
                OrdenResponse o = ordenes.obtenerPorToken(tbkToken);
                ordenes.marcarFallida(o.id(), EstadoOrden.RECHAZADA);
                return destinoFallo(tbkToken, "cancelado");
            }
            // El cliente se demoró demasiado en Webpay: solo llega la orden de compra.
            // La orden queda PENDIENTE y la tarea programada la expira y devuelve el stock.
            if (tbkOrdenCompra != null && !tbkOrdenCompra.isBlank()) return destinoFallo(null, "tiempo-agotado");
        } catch (NotFoundException e) {
            log.warn("Retorno de Webpay con un token desconocido");
        }
        return destinoFallo(null, "invalido");
    }

    /** Confirma el pago con Transbank y actualiza la orden. */
    private String confirmarPago(String token) {
        OrdenResponse orden = ordenes.obtenerPorToken(token);
        // Si el cliente recarga la página de retorno, no se confirma dos veces.
        if (orden.estado() != EstadoOrden.PENDIENTE)
            return orden.estado() == EstadoOrden.PAGADA ? destinoExito(token) : destinoFallo(token, "rechazado");
        try {
            var r = transaction.commit(token);
            // Aprobado = estado AUTHORIZED, código de respuesta 0 y monto igual al de la orden.
            boolean aprobado = "AUTHORIZED".equals(r.getStatus()) && r.getResponseCode() == 0
                    && orden.total().setScale(0, RoundingMode.HALF_UP).compareTo(BigDecimal.valueOf(r.getAmount()).setScale(0, RoundingMode.HALF_UP)) == 0;
            if (aprobado) {
                ordenes.marcarPagada(orden.id(), r.getAuthorizationCode());
                return destinoExito(token);
            }
            ordenes.marcarFallida(orden.id(), EstadoOrden.RECHAZADA);
            return destinoFallo(token, "rechazado");
        } catch (Exception e) {
            log.error("Error al confirmar el pago de la orden {}: {}", orden.id(), e.getMessage());
            ordenes.marcarFallida(orden.id(), EstadoOrden.RECHAZADA);
            return destinoFallo(token, "error");
        }
    }

    /** Resumen de la compra para las vistas "compra exitosa" y "pago fallido". */
    public OrdenResponse resultado(String token) {
        return ordenes.obtenerPorToken(token);
    }

    // Rutas del frontend a las que se redirige al cliente.
    private String destinoExito(String token) {
        return frontendUrl + "/compra-exitosa?token=" + token;
    }

    private String destinoFallo(String token, String motivo) {
        return frontendUrl + "/pago-fallido?motivo=" + motivo + (token != null ? "&token=" + token : "");
    }
}
