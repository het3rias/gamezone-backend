package cl.gamezone.config;

import cl.transbank.common.IntegrationApiKeys;
import cl.transbank.common.IntegrationCommerceCodes;
import cl.transbank.common.IntegrationType;
import cl.transbank.webpay.common.WebpayOptions;
import cl.transbank.webpay.webpayplus.WebpayPlus;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class WebpayConfig {

    // Cliente de Webpay Plus configurado para el AMBIENTE DE INTEGRACIÓN (pruebas).
    // Usa el código de comercio y la llave que Transbank publica para pruebas, por eso no hay
    // secretos que ocultar. Con tarjetas de prueba no se mueve dinero real.
    // Pasar a producción requiere un contrato con Transbank y credenciales propias.
    @Bean
    public WebpayPlus.Transaction webpayTransaction() {
        return new WebpayPlus.Transaction(new WebpayOptions(
                IntegrationCommerceCodes.WEBPAY_PLUS,
                IntegrationApiKeys.WEBPAY,
                IntegrationType.TEST));
    }
}
