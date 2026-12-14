package cl.gamezone.config;

import cl.gamezone.service.OrdenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Si un cliente cierra la ventana de Webpay, su orden queda PENDIENTE con el stock reservado.
 * Esta tarea revisa cada cierto tiempo y expira las que llevan demasiado esperando, devolviendo el stock.
 */
@Component
public class OrdenesPendientesJob {
    private static final Logger log = LoggerFactory.getLogger(OrdenesPendientesJob.class);
    private final OrdenService ordenes;
    private final long expiracionMinutos;

    public OrdenesPendientesJob(OrdenService ordenes, @Value("${app.pagos.expiracion-minutos}") long expiracionMinutos) {
        this.ordenes = ordenes;
        this.expiracionMinutos = expiracionMinutos;
    }

    @Scheduled(fixedDelayString = "${app.pagos.revision-ms}")
    public void expirarPendientes() {
        int n = ordenes.expirarPendientes(LocalDateTime.now().minusMinutes(expiracionMinutos));
        if (n > 0) log.info("{} orden(es) expirada(s) por falta de pago", n);
    }
}
