package cl.gamezone;

import cl.gamezone.dto.Dtos.*;
import cl.gamezone.model.EstadoOrden;
import cl.gamezone.service.CorreoEventos;
import cl.gamezone.service.EmailService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Correos de bienvenida y boleta. El envío real (SMTP) se reemplaza por un doble de prueba. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CorreoTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @MockBean EmailService emailService;

    private static final String API = "/api/v1";

    private OrdenResponse ordenEjemplo() {
        return new OrdenResponse(7L, LocalDateTime.of(2026, 12, 14, 10, 0), EstadoOrden.PAGADA, new BigDecimal("11900"),
                "Calle <1>", "Tarapacá", "Iquique", new UsuarioResumen(1L, "Ana <b>Pérez</b>", "ana@gmail.com"),
                List.of(new DetalleResponse(1L, "Zelda", 2, new BigDecimal("5950"), new BigDecimal("11900"))),
                "WEBPAY PLUS", "GZ-7", "GZ-7", "A-12345");
    }

    @Test void checkoutPagadoPublicaLaBoleta() throws Exception {
        var login = mvc.perform(post(API + "/auth/login").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("correo", "cliente@gmail.com", "password", "1234")))).andReturn();
        String token = mapper.readTree(login.getResponse().getContentAsString()).get("token").asText();
        JsonNode prods = mapper.readTree(mvc.perform(get(API + "/productos")).andReturn().getResponse().getContentAsString());
        long pid = 0;
        for (JsonNode p : prods) if (p.get("stock").asInt() >= 2) { pid = p.get("id").asLong(); break; }
        mvc.perform(post(API + "/ordenes").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("direccion", "Calle 1", "region", "Tarapacá", "comuna", "Iquique",
                        "items", List.of(Map.of("productoId", pid, "cantidad", 1)))))).andExpect(status().isCreated());
        ArgumentCaptor<CorreoEventos.CompraPagada> c = ArgumentCaptor.forClass(CorreoEventos.CompraPagada.class);
        // EmailService está simulado: se comprueba que el evento llega al listener
        verify(emailService, timeout(3000)).alPagar(c.capture());
        assertEquals("cliente@gmail.com", c.getValue().orden().usuario().correo());
        assertEquals(EstadoOrden.PAGADA, c.getValue().orden().estado());
    }

    @Test void pagoRechazadoNoEnviaBoleta() throws Exception {
        var login = mvc.perform(post(API + "/auth/login").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("correo", "cliente@gmail.com", "password", "1234")))).andReturn();
        String token = mapper.readTree(login.getResponse().getContentAsString()).get("token").asText();
        mvc.perform(post(API + "/ordenes").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("direccion", "Calle 1", "region", "Tarapacá", "comuna", "Iquique",
                        "items", List.of(Map.of("productoId", 1, "cantidad", 1)), "pago", Map.of("metodo", "SIMULADO", "resultadoSimulado", "RECHAZADO")))))
                .andExpect(status().isPaymentRequired());
        verify(emailService, after(500).never()).alPagar(any());
    }

    @Test void registroPublicaLaBienvenida() throws Exception {
        var body = Map.of("run", "765432103", "nombre", "Nuevo", "apellidos", "Cliente", "correo", "nuevo.correo@gmail.com", "password", "clave1234",
                "fechaNacimiento", "2000-01-01", "region", "Tarapacá", "comuna", "Iquique", "direccion", "Calle 9");
        mvc.perform(post(API + "/auth/registro").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body))).andExpect(status().isCreated());
        verify(emailService, timeout(3000)).alRegistrarse(any());
    }
}

/** Contenido de los correos y comportamiento sin SMTP (no usa Spring). */
class EmailContenidoTest {
    private OrdenResponse orden() {
        return new OrdenResponse(7L, LocalDateTime.of(2026, 12, 14, 10, 0), EstadoOrden.PAGADA, new BigDecimal("11900"),
                "Calle <1>", "Tarapacá", "Iquique", new UsuarioResumen(1L, "Ana <b>Pérez</b>", "ana@gmail.com"),
                List.of(new DetalleResponse(1L, "Zelda", 2, new BigDecimal("5950"), new BigDecimal("11900"))),
                "WEBPAY PLUS", "GZ-7", "GZ-7", "A-12345");
    }

    @Test void boletaIncluyeDetalleTotalIvaYEscapaHtml() {
        var svc = new EmailService(mock(JavaMailSender.class), "tienda@gmail.com", "http://localhost:5173");
        String html = svc.htmlBoleta(orden());
        assertTrue(html.contains("Boleta N") && html.contains(" 7</h2>"));
        assertTrue(html.contains("Zelda"));
        assertTrue(html.contains("$11.900"));
        assertTrue(html.contains("$10.000"), "neto");
        assertTrue(html.contains("$1.900"), "IVA 19%");
        assertTrue(html.contains("A-12345"));
        assertFalse(html.contains("<b>Pérez</b>"), "el nombre debe ir escapado");
        assertTrue(html.contains("Calle &lt;1&gt;"));
    }

    @Test void bienvenidaSaludaYEscapa() {
        var svc = new EmailService(mock(JavaMailSender.class), "tienda@gmail.com", "http://localhost:5173");
        String html = svc.htmlBienvenida("Ana <script>");
        assertTrue(html.contains("Bienvenido a GameZone"));
        assertFalse(html.contains("<script>"));
    }

    @Test void sinRemitenteNoIntentaEnviar() {
        var sender = mock(JavaMailSender.class);
        new EmailService(sender, "", "http://localhost:5173").alPagar(new CorreoEventos.CompraPagada(orden()));
        verifyNoInteractions(sender);
    }

    @Test void enviaUnMensajeMimeConDestinoYAsunto() throws Exception {
        var sender = mock(JavaMailSender.class);
        MimeMessage m = new MimeMessage((Session) null);
        when(sender.createMimeMessage()).thenReturn(m);
        new EmailService(sender, "tienda@gmail.com", "http://localhost:5173").alPagar(new CorreoEventos.CompraPagada(orden()));
        verify(sender).send(m);
        assertEquals("ana@gmail.com", m.getAllRecipients()[0].toString());
        assertTrue(m.getSubject().contains("boleta"));
    }

    @Test void siElServidorFallaNoLanzaExcepcion() {
        var sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        doThrow(new org.springframework.mail.MailSendException("smtp caído")).when(sender).send(any(MimeMessage.class));
        assertDoesNotThrow(() -> new EmailService(sender, "tienda@gmail.com", "http://localhost:5173").alRegistrarse(new CorreoEventos.UsuarioRegistrado("Ana", "ana@gmail.com")));
    }
}
