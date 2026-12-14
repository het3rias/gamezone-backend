package cl.gamezone.service;

import cl.gamezone.dto.Dtos.PagoRequest;
import cl.gamezone.exception.ApiExceptions.BadRequestException;
import cl.gamezone.exception.ApiExceptions.PagoRechazadoException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.YearMonth;

/**
 * Pasarela de pago SIMULADA. No se conecta a ningún procesador real ni guarda datos de tarjeta:
 * solo valida el formato, decide el resultado y devuelve una referencia de transacción.
 * <ul>
 *   <li>SIMULADO: aprobado salvo que se pida resultadoSimulado = RECHAZADO.</li>
 *   <li>TARJETA: valida número (Luhn), titular, vencimiento y CVV. Las tarjetas de prueba terminadas en 0002 son rechazadas.</li>
 * </ul>
 */
@Service
public class PagoService {
    public record Resultado(String metodo, String referencia) {}

    private static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom azar = new SecureRandom();

    public Resultado procesar(PagoRequest p, BigDecimal monto) {
        String metodo = p == null || p.metodo() == null || p.metodo().isBlank() ? "SIMULADO" : p.metodo().toUpperCase();
        if (monto == null || monto.signum() < 0) throw new BadRequestException("El monto a pagar no es válido");
        // Productos gratuitos: no hay nada que cobrar, la orden se registra sin pasar por la pasarela.
        if (monto.signum() == 0) return new Resultado("SIN COSTO", referencia());
        if (metodo.equals("SIMULADO")) {
            if (p != null && "RECHAZADO".equalsIgnoreCase(p.resultadoSimulado()))
                throw new PagoRechazadoException("Pago rechazado (simulación). No se realizó ningún cobro.");
            return new Resultado("SIMULADO", referencia());
        }
        String numero = p.numeroTarjeta() == null ? "" : p.numeroTarjeta().replaceAll("[\\s-]", "");
        if (!numero.matches("\\d{13,19}") || !luhn(numero)) throw new BadRequestException("El número de tarjeta no es válido");
        if (p.titular() == null || p.titular().isBlank()) throw new BadRequestException("El titular de la tarjeta es obligatorio");
        validarVencimiento(p.vencimiento());
        if (p.cvv() == null || !p.cvv().matches("\\d{3,4}")) throw new BadRequestException("El CVV debe tener 3 o 4 dígitos");
        if (numero.endsWith("0002")) throw new PagoRechazadoException("Pago rechazado: la tarjeta fue declinada por el emisor (simulación).");
        // Solo se conservan los últimos 4 dígitos; el número completo y el CVV nunca se almacenan.
        return new Resultado("TARJETA ****" + numero.substring(numero.length() - 4), referencia());
    }

    static void validarVencimiento(String v) {
        if (v == null || !v.matches("(0[1-9]|1[0-2])/\\d{2}")) throw new BadRequestException("El vencimiento debe tener formato MM/AA");
        YearMonth fin = YearMonth.of(2000 + Integer.parseInt(v.substring(3)), Integer.parseInt(v.substring(0, 2)));
        if (fin.isBefore(YearMonth.now())) throw new BadRequestException("La tarjeta está vencida");
    }

    static boolean luhn(String n) {
        int suma = 0;
        boolean doble = false;
        for (int i = n.length() - 1; i >= 0; i--) {
            int d = n.charAt(i) - '0';
            if (doble) { d *= 2; if (d > 9) d -= 9; }
            suma += d;
            doble = !doble;
        }
        return suma % 10 == 0;
    }

    private String referencia() {
        StringBuilder sb = new StringBuilder("GZ-");
        for (int i = 0; i < 10; i++) sb.append(ALFABETO.charAt(azar.nextInt(ALFABETO.length())));
        return sb.toString();
    }
}
