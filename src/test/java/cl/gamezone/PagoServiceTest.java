package cl.gamezone;

import cl.gamezone.dto.Dtos.PagoRequest;
import cl.gamezone.exception.ApiExceptions.BadRequestException;
import cl.gamezone.exception.ApiExceptions.PagoRechazadoException;
import cl.gamezone.service.PagoService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.*;

/** Pruebas unitarias de la pasarela de pago simulada. */
class PagoServiceTest {
    private final PagoService pagos = new PagoService();
    private static final BigDecimal MONTO = BigDecimal.valueOf(10000);

    private static String vencimientoFuturo() {
        YearMonth y = YearMonth.now().plusYears(2);
        return String.format("%02d/%02d", y.getMonthValue(), y.getYear() % 100);
    }

    private static PagoRequest tarjeta(String numero, String venc, String cvv) {
        return new PagoRequest("TARJETA", null, numero, "Benjamin Suazo", venc, cvv);
    }

    @Test void sinDatosDePagoSeUsaElPagoSimuladoAprobado() {
        var r = pagos.procesar(null, MONTO);
        assertEquals("SIMULADO", r.metodo());
        assertTrue(r.referencia().startsWith("GZ-"));
    }

    @Test void pagoSimuladoPuedeSerRechazado() {
        assertThrows(PagoRechazadoException.class, () -> pagos.procesar(new PagoRequest("SIMULADO", "RECHAZADO", null, null, null, null), MONTO));
    }

    @Test void tarjetaValidaGuardaSoloLosUltimosCuatroDigitos() {
        var r = pagos.procesar(tarjeta("4111 1111 1111 1111", vencimientoFuturo(), "123"), MONTO);
        assertEquals("TARJETA ****1111", r.metodo());
        assertFalse(r.metodo().contains("4111 1111"));
    }

    @Test void tarjetaConNumeroInvalidoEsRechazadaPorFormato() {
        assertThrows(BadRequestException.class, () -> pagos.procesar(tarjeta("4111111111111112", vencimientoFuturo(), "123"), MONTO));
        assertThrows(BadRequestException.class, () -> pagos.procesar(tarjeta("abc", vencimientoFuturo(), "123"), MONTO));
    }

    @Test void tarjetaDeclinadaTerminadaEn0002() {
        assertThrows(PagoRechazadoException.class, () -> pagos.procesar(tarjeta("4000000000000002", vencimientoFuturo(), "123"), MONTO));
    }

    @Test void validaVencimientoYCvv() {
        assertThrows(BadRequestException.class, () -> pagos.procesar(tarjeta("4111111111111111", "01/20", "123"), MONTO));
        assertThrows(BadRequestException.class, () -> pagos.procesar(tarjeta("4111111111111111", "13/30", "123"), MONTO));
        assertThrows(BadRequestException.class, () -> pagos.procesar(tarjeta("4111111111111111", vencimientoFuturo(), "12"), MONTO));
    }

    @Test void exigeTitularYMontoPositivo() {
        assertThrows(BadRequestException.class, () -> pagos.procesar(new PagoRequest("TARJETA", null, "4111111111111111", " ", vencimientoFuturo(), "123"), MONTO));
        assertThrows(BadRequestException.class, () -> pagos.procesar(null, BigDecimal.valueOf(-1)));
    }

    @Test void montoCeroNoPasaPorLaPasarela() {
        assertEquals("SIN COSTO", pagos.procesar(null, BigDecimal.ZERO).metodo());
    }
}
