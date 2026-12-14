package cl.gamezone.controller;

import cl.gamezone.dto.Dtos.*;
import cl.gamezone.service.PagoWebpayService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/pagos/webpay")
@Tag(name = "Pagos Webpay Plus", description = "Pago con Webpay Plus (ambiente de integración de Transbank)")
public class PagoWebpayController {
    private final PagoWebpayService pagos;

    public PagoWebpayController(PagoWebpayService pagos) {
        this.pagos = pagos;
    }

    @PostMapping("/iniciar")
    @Operation(summary = "Iniciar pago con Webpay Plus",
            description = "Crea la orden PENDIENTE (reserva el stock) y la transacción en Webpay. El frontend debe enviar al cliente a `url` con un formulario POST que lleve `token` en un campo oculto llamado `token_ws`. Requiere sesión.")
    public ResponseEntity<IniciarPagoResponse> iniciar(@Valid @RequestBody OrdenRequest request, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pagos.iniciar(request, auth.getName()));
    }

    @RequestMapping(value = "/retorno", method = {RequestMethod.GET, RequestMethod.POST})
    @Operation(summary = "Retorno de Webpay (redirige al frontend)",
            description = "Webpay devuelve aquí al cliente: GET si completó el pago, POST si volvió sin completarlo. Confirma o cancela la transacción y redirige (302) a /compra-exitosa o /pago-fallido del frontend. Público.")
    public ResponseEntity<Void> retorno(@RequestParam(name = "token_ws", required = false) String tokenWs,
                                        @RequestParam(name = "TBK_TOKEN", required = false) String tbkToken,
                                        @RequestParam(name = "TBK_ORDEN_COMPRA", required = false) String tbkOrdenCompra) {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(pagos.procesarRetorno(tokenWs, tbkToken, tbkOrdenCompra))).build();
    }

    @GetMapping("/resultado")
    @Operation(summary = "Resumen de una compra por token de Webpay", description = "Usado por las vistas de compra exitosa y pago fallido. El token es largo e imposible de adivinar. Público.")
    public OrdenResponse resultado(@RequestParam("token") String token) {
        return pagos.resultado(token);
    }
}
