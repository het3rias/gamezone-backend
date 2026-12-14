package cl.gamezone.service;

import cl.gamezone.dto.Dtos.DetalleResponse;
import cl.gamezone.dto.Dtos.OrdenResponse;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Envía los correos de bienvenida y de boleta. Es asíncrono y tolerante a fallas: si el correo no está
 * configurado o el servidor SMTP falla, solo se deja un aviso en el log y la compra/registro no se ven afectados.
 */
@Service
public class EmailService {
    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    // Pesos chilenos con punto como separador de miles, sin depender del idioma del servidor
    private static final java.text.DecimalFormatSymbols SIMBOLOS = new java.text.DecimalFormatSymbols(Locale.ROOT);
    static { SIMBOLOS.setGroupingSeparator('.'); }

    private final JavaMailSender sender;
    private final String remitente;
    private final String frontendUrl;

    public EmailService(JavaMailSender sender, @Value("${app.mail.from:}") String remitente, @Value("${app.frontend.url}") String frontendUrl) {
        this.sender = sender;
        this.remitente = remitente;
        this.frontendUrl = frontendUrl;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alRegistrarse(CorreoEventos.UsuarioRegistrado e) {
        enviar(e.correo(), "¡Bienvenido a GameZone, " + e.nombre() + "!", htmlBienvenida(e.nombre()));
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alPagar(CorreoEventos.CompraPagada e) {
        enviar(e.orden().usuario().correo(), "Tu boleta GameZone N° " + e.orden().id(), htmlBoleta(e.orden()));
    }

    private void enviar(String para, String asunto, String html) {
        if (remitente == null || remitente.isBlank()) {
            log.warn("Correo no configurado (MAIL_USER): no se envió \"{}\" a {}", asunto, para);
            return;
        }
        try {
            MimeMessage m = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(m, "UTF-8");
            h.setFrom(remitente, "GameZone");
            h.setTo(para);
            h.setSubject(asunto);
            h.setText(html, true);
            sender.send(m);
            log.info("Correo enviado a {}: {}", para, asunto);
        } catch (Exception ex) {
            log.error("No se pudo enviar el correo \"{}\" a {}: {}", asunto, para, ex.getMessage());
        }
    }

    // ---------- Contenido (HTML) ----------

    static String esc(String s) {
        return HtmlUtils.htmlEscape(s == null ? "" : s);
    }

    static String clp(BigDecimal v) {
        return "$" + new java.text.DecimalFormat("#,##0", SIMBOLOS).format(v.setScale(0, RoundingMode.HALF_UP));
    }

    public String htmlBienvenida(String nombre) {
        return marco("¡Bienvenido a GameZone!",
                "<p>Hola " + esc(nombre) + ",</p>"
                + "<p>Tu cuenta fue creada con éxito. Ya puedes explorar el catálogo, guardar juegos en tu carrito y comprar con Webpay Plus.</p>"
                + "<p><a href=\"" + esc(frontendUrl) + "/productos\" style=\"background:#198754;color:#fff;padding:10px 18px;border-radius:6px;text-decoration:none\">Ver juegos</a></p>"
                + "<p style=\"color:#666;font-size:12px\">Si no creaste esta cuenta, ignora este mensaje.</p>");
    }

    public String htmlBoleta(OrdenResponse o) {
        BigDecimal total = o.total().setScale(0, RoundingMode.HALF_UP);
        BigDecimal neto = total.divide(new BigDecimal("1.19"), 0, RoundingMode.HALF_UP);
        BigDecimal iva = total.subtract(neto);
        StringBuilder filas = new StringBuilder();
        for (DetalleResponse d : o.detalles())
            filas.append("<tr><td style=\"padding:6px;border-bottom:1px solid #eee\">").append(esc(d.nombre()))
                    .append("</td><td style=\"padding:6px;border-bottom:1px solid #eee;text-align:center\">").append(d.cantidad())
                    .append("</td><td style=\"padding:6px;border-bottom:1px solid #eee;text-align:right\">").append(clp(d.precioUnitario()))
                    .append("</td><td style=\"padding:6px;border-bottom:1px solid #eee;text-align:right\">").append(clp(d.subtotal())).append("</td></tr>");
        String pago = esc(o.metodoPago() == null ? "—" : o.metodoPago())
                + (o.referenciaPago() != null ? " · Referencia " + esc(o.referenciaPago()) : "")
                + (o.codigoAutorizacion() != null ? " · Autorización " + esc(o.codigoAutorizacion()) : "");
        return marco("Boleta N° " + o.id(),
                "<p>Hola " + esc(o.usuario().nombre()) + ", gracias por tu compra. Este es el detalle:</p>"
                + "<p><b>Fecha:</b> " + o.fecha().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm")) + "<br>"
                + "<b>Despacho a:</b> " + esc(o.direccion()) + ", " + esc(o.comuna()) + ", " + esc(o.region()) + "<br>"
                + "<b>Método de pago:</b> " + pago + "</p>"
                + "<table style=\"width:100%;border-collapse:collapse;font-size:14px\"><tr style=\"background:#1b2a49;color:#fff\">"
                + "<th style=\"padding:6px;text-align:left\">Producto</th><th style=\"padding:6px\">Cant.</th><th style=\"padding:6px;text-align:right\">Precio</th><th style=\"padding:6px;text-align:right\">Subtotal</th></tr>"
                + filas + "</table>"
                + "<p style=\"text-align:right\">Neto: " + clp(neto) + "<br>IVA (19%): " + clp(iva) + "<br><b style=\"font-size:16px\">Total pagado: " + clp(total) + "</b></p>"
                + "<p style=\"color:#666;font-size:12px\">Comprobante de compra de GameZone, proyecto académico (DSY1104). Pago en ambiente de pruebas: no se realizó ningún cobro real y este documento no tiene validez tributaria.</p>");
    }

    private String marco(String titulo, String cuerpo) {
        return "<div style=\"font-family:Arial,sans-serif;max-width:600px;margin:auto;border:1px solid #ddd;border-radius:8px;overflow:hidden\">"
                + "<div style=\"background:#1b2a49;color:#fff;padding:16px 20px;font-size:20px\">🎮 GameZone</div>"
                + "<div style=\"padding:20px\"><h2 style=\"margin-top:0\">" + esc(titulo) + "</h2>" + cuerpo + "</div></div>";
    }
}
