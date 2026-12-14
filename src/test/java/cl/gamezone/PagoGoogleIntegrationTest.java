package cl.gamezone;

import cl.gamezone.exception.ApiExceptions.BadRequestException;
import cl.gamezone.service.GoogleTokenVerifier;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pasarela de pago simulada en el checkout e inicio de sesión con Google (verificador simulado). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PagoGoogleIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @MockBean GoogleTokenVerifier google;

    private static final String API = "/api/v1";

    private JsonNode json(ResultActions r) throws Exception {
        return mapper.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private ResultActions peticion(String url, String token, Object body) throws Exception {
        var b = post(url).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
        if (token != null) b.header("Authorization", "Bearer " + token);
        return mvc.perform(b);
    }

    private String tokenCliente() throws Exception {
        return json(peticion(API + "/auth/login", null, Map.of("correo", "cliente@gmail.com", "password", "1234")).andExpect(status().isOk())).get("token").asText();
    }

    private JsonNode primerProducto() throws Exception {
        return json(mvc.perform(get(API + "/productos"))).get(0);
    }

    private int stock(long id) throws Exception {
        return json(mvc.perform(get(API + "/productos/" + id))).get("stock").asInt();
    }

    private Map<String, Object> orden(long productoId, Map<String, Object> pago) {
        var m = new java.util.HashMap<String, Object>();
        m.put("direccion", "Calle 1"); m.put("region", "Tarapacá"); m.put("comuna", "Iquique");
        m.put("items", List.of(Map.of("productoId", productoId, "cantidad", 1)));
        if (pago != null) m.put("pago", pago);
        return m;
    }

    private static String venc() {
        YearMonth y = YearMonth.now().plusYears(2);
        return String.format("%02d/%02d", y.getMonthValue(), y.getYear() % 100);
    }

    @Test @Order(1) void pagoSimuladoAprobadoRegistraMetodoYReferencia() throws Exception {
        long id = primerProducto().get("id").asLong();
        var o = json(peticion(API + "/ordenes", tokenCliente(), orden(id, Map.of("metodo", "SIMULADO"))).andExpect(status().isCreated()));
        assertEquals("PAGADA", o.get("estado").asText());
        assertEquals("SIMULADO", o.get("metodoPago").asText());
        assertTrue(o.get("referenciaPago").asText().startsWith("GZ-"));
    }

    @Test @Order(2) void pagoSimuladoRechazadoNoDescuentaStockNiCreaOrden() throws Exception {
        long id = primerProducto().get("id").asLong();
        int antes = stock(id);
        var r = json(peticion(API + "/ordenes", tokenCliente(), orden(id, Map.of("metodo", "SIMULADO", "resultadoSimulado", "RECHAZADO"))).andExpect(status().isPaymentRequired()));
        assertTrue(r.get("mensaje").asText().contains("rechazado"));
        assertEquals(antes, stock(id));
    }

    @Test @Order(3) void pagoConTarjetaValidaNoDevuelveElNumeroCompleto() throws Exception {
        long id = primerProducto().get("id").asLong();
        var pago = Map.<String, Object>of("metodo", "TARJETA", "numeroTarjeta", "4111111111111111", "titular", "Benjamin Suazo", "vencimiento", venc(), "cvv", "123");
        var res = peticion(API + "/ordenes", tokenCliente(), orden(id, pago)).andExpect(status().isCreated());
        String cuerpo = res.andReturn().getResponse().getContentAsString();
        assertTrue(cuerpo.contains("TARJETA ****1111"));
        assertFalse(cuerpo.contains("4111111111111111"));
        assertFalse(cuerpo.contains("\"cvv\""));
    }

    @Test @Order(4) void tarjetaInvalidaOVencidaDevuelve400() throws Exception {
        long id = primerProducto().get("id").asLong();
        int antes = stock(id);
        var mala = Map.<String, Object>of("metodo", "TARJETA", "numeroTarjeta", "4111111111111112", "titular", "B", "vencimiento", venc(), "cvv", "123");
        peticion(API + "/ordenes", tokenCliente(), orden(id, mala)).andExpect(status().isBadRequest());
        var vencida = Map.<String, Object>of("metodo", "TARJETA", "numeroTarjeta", "4111111111111111", "titular", "B", "vencimiento", "01/20", "cvv", "123");
        peticion(API + "/ordenes", tokenCliente(), orden(id, vencida)).andExpect(status().isBadRequest());
        assertEquals(antes, stock(id));
    }

    @Test @Order(5) void tarjetaDeclinadaDevuelve402() throws Exception {
        long id = primerProducto().get("id").asLong();
        var pago = Map.<String, Object>of("metodo", "TARJETA", "numeroTarjeta", "4000000000000002", "titular", "B", "vencimiento", venc(), "cvv", "123");
        peticion(API + "/ordenes", tokenCliente(), orden(id, pago)).andExpect(status().isPaymentRequired());
    }

    @Test @Order(6) void metodoDePagoDesconocidoDevuelve400() throws Exception {
        long id = primerProducto().get("id").asLong();
        peticion(API + "/ordenes", tokenCliente(), orden(id, Map.of("metodo", "BITCOIN"))).andExpect(status().isBadRequest());
    }

    @Test @Order(7) void ordenSinPagoSigueFuncionandoComoSimulado() throws Exception {
        long id = primerProducto().get("id").asLong();
        var o = json(peticion(API + "/ordenes", tokenCliente(), orden(id, null)).andExpect(status().isCreated()));
        assertEquals("SIMULADO", o.get("metodoPago").asText());
    }

    // ---------- Google ----------
    @Test @Order(8) void googleCreaClienteNuevoYLuegoReutilizaLaCuenta() throws Exception {
        when(google.verificar(anyString())).thenReturn(new GoogleTokenVerifier.GoogleInfo("nuevo.google@gmail.com", "Nuevo", "Google"));
        var r1 = json(peticion(API + "/auth/google", null, Map.of("credential", "token-ok")).andExpect(status().isOk()));
        assertEquals("CLIENTE", r1.get("usuario").get("rol").asText());
        assertEquals("nuevo.google@gmail.com", r1.get("usuario").get("correo").asText());
        assertFalse(r1.get("token").asText().isBlank());
        var r2 = json(peticion(API + "/auth/google", null, Map.of("credential", "token-ok")).andExpect(status().isOk()));
        assertEquals(r1.get("usuario").get("id").asLong(), r2.get("usuario").get("id").asLong());
        mvc.perform(get(API + "/auth/me").header("Authorization", "Bearer " + r1.get("token").asText())).andExpect(status().isOk());
    }

    @Test @Order(9) void googleEntraALaCuentaExistenteConSuRol() throws Exception {
        when(google.verificar(anyString())).thenReturn(new GoogleTokenVerifier.GoogleInfo("admin@duoc.cl", "Admin", "GameZone"));
        var r = json(peticion(API + "/auth/google", null, Map.of("credential", "token-ok")).andExpect(status().isOk()));
        assertEquals("ADMIN", r.get("usuario").get("rol").asText());
    }

    @Test @Order(10) void googleRechazaDominiosNoPermitidos() throws Exception {
        when(google.verificar(anyString())).thenReturn(new GoogleTokenVerifier.GoogleInfo("alguien@outlook.com", "A", "B"));
        peticion(API + "/auth/google", null, Map.of("credential", "token-ok")).andExpect(status().isBadRequest());
    }

    @Test @Order(11) void googleConTokenInvalidoDevuelve401() throws Exception {
        when(google.verificar(anyString())).thenThrow(new BadCredentialsException("Token de Google inválido o expirado"));
        var r = json(peticion(API + "/auth/google", null, Map.of("credential", "falso")).andExpect(status().isUnauthorized()));
        assertTrue(r.get("mensaje").asText().contains("Google"));
    }

    @Test @Order(12) void googleSinConfigurarDevuelve400() throws Exception {
        when(google.verificar(anyString())).thenThrow(new BadRequestException("El inicio de sesión con Google no está configurado"));
        peticion(API + "/auth/google", null, Map.of("credential", "x")).andExpect(status().isBadRequest());
        peticion(API + "/auth/google", null, Map.of("credential", " ")).andExpect(status().isBadRequest());
    }
}
