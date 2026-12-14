package cl.gamezone;

import cl.gamezone.service.OrdenService;
import cl.transbank.webpay.exception.TransactionCreateException;
import cl.transbank.webpay.webpayplus.WebpayPlus;
import cl.transbank.webpay.webpayplus.responses.WebpayPlusTransactionCommitResponse;
import cl.transbank.webpay.webpayplus.responses.WebpayPlusTransactionCreateResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Flujo de pago con Webpay Plus. El SDK de Transbank se reemplaza por un doble de prueba (no se llama a Transbank). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PagoWebpayIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired OrdenService ordenService;
    @MockBean WebpayPlus.Transaction transaction;

    private static final String API = "/api/v1";
    private static final String FRONT = "http://localhost:5173";

    private JsonNode json(ResultActions r) throws Exception {
        return mapper.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private String tokenCliente() throws Exception {
        var b = post(API + "/auth/login").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("correo", "cliente@gmail.com", "password", "1234")));
        return json(mvc.perform(b).andExpect(status().isOk())).get("token").asText();
    }

    private JsonNode productoConStock() throws Exception {
        for (JsonNode p : json(mvc.perform(get(API + "/productos"))))
            if (p.get("stock").asInt() >= 5 && p.get("precio").asInt() > 0) return p;
        throw new IllegalStateException("sin producto con stock");
    }

    private int stock(long id) throws Exception {
        return json(mvc.perform(get(API + "/productos/" + id))).get("stock").asInt();
    }

    private Map<String, Object> pedido(long productoId, int cantidad) {
        return Map.of("direccion", "Calle 1", "region", "Tarapacá", "comuna", "Iquique", "items", List.of(Map.of("productoId", productoId, "cantidad", cantidad)));
    }

    private WebpayPlusTransactionCreateResponse respuestaCreate(String token) {
        var r = mock(WebpayPlusTransactionCreateResponse.class);
        when(r.getToken()).thenReturn(token);
        when(r.getUrl()).thenReturn("https://webpay3gint.transbank.cl/webpayserver/initTransaction");
        return r;
    }

    private WebpayPlusTransactionCommitResponse respuestaCommit(String status, int codigo, double monto, String autorizacion) {
        var r = mock(WebpayPlusTransactionCommitResponse.class);
        when(r.getStatus()).thenReturn(status);
        when(r.getResponseCode()).thenReturn((byte) codigo);
        when(r.getAmount()).thenReturn(monto);
        when(r.getAuthorizationCode()).thenReturn(autorizacion);
        return r;
    }

    /** Inicia un pago y devuelve {orden, token}. */
    private JsonNode iniciar(long productoId, int cantidad, String token) throws Exception {
        var respCreate = respuestaCreate(token);
        when(transaction.create(anyString(), anyString(), anyDouble(), anyString())).thenReturn(respCreate);
        var res = json(mvc.perform(post(API + "/pagos/webpay/iniciar").header("Authorization", "Bearer " + tokenCliente())
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(pedido(productoId, cantidad)))).andExpect(status().isCreated()));
        assertEquals(token, res.get("token").asText());
        return res;
    }

    private JsonNode orden(long id) throws Exception {
        return json(mvc.perform(get(API + "/ordenes/" + id).header("Authorization", "Bearer " + tokenCliente())).andExpect(status().isOk()));
    }

    private String ubicacion(ResultActions r) {
        return r.andReturn().getResponse().getHeader("Location");
    }

    @Test void iniciarCreaOrdenPendienteReservaStockYEntregaUrlYToken() throws Exception {
        var p = productoConStock(); long pid = p.get("id").asLong(); int antes = stock(pid);
        String tk = "tok-" + UUID.randomUUID();
        var res = iniciar(pid, 2, tk);
        assertTrue(res.get("url").asText().contains("transbank"));
        var o = orden(res.get("idOrden").asLong());
        assertEquals("PENDIENTE", o.get("estado").asText());
        assertEquals("WEBPAY PLUS", o.get("metodoPago").asText());
        assertEquals("GZ-" + res.get("idOrden").asLong(), o.get("ordenCompra").asText());
        assertEquals(antes - 2, stock(pid));
        verify(transaction).create(eq("GZ-" + res.get("idOrden").asLong()), anyString(), anyDouble(), eq("http://localhost:8080/api/v1/pagos/webpay/retorno"));
    }

    @Test void iniciarExigeSesion() throws Exception {
        mvc.perform(post(API + "/pagos/webpay/iniciar").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(pedido(1, 1))))
                .andExpect(status().isUnauthorized());
    }

    @Test void retornoAprobadoMarcaPagadaYNoConfirmaDosVeces() throws Exception {
        var p = productoConStock(); long pid = p.get("id").asLong(); int antes = stock(pid);
        String tk = "tok-" + UUID.randomUUID();
        var res = iniciar(pid, 1, tk);
        long oid = res.get("idOrden").asLong();
        double total = orden(oid).get("total").asDouble();
        var rc = respuestaCommit("AUTHORIZED", 0, total, "123456");
        when(transaction.commit(tk)).thenReturn(rc);

        var r1 = mvc.perform(get(API + "/pagos/webpay/retorno").param("token_ws", tk)).andExpect(status().isFound());
        assertEquals(FRONT + "/compra-exitosa?token=" + tk, ubicacion(r1));
        var o = orden(oid);
        assertEquals("PAGADA", o.get("estado").asText());
        assertEquals("123456", o.get("codigoAutorizacion").asText());
        assertEquals(antes - 1, stock(pid));

        // El cliente recarga la página de retorno: no se vuelve a confirmar
        var r2 = mvc.perform(get(API + "/pagos/webpay/retorno").param("token_ws", tk)).andExpect(status().isFound());
        assertEquals(FRONT + "/compra-exitosa?token=" + tk, ubicacion(r2));
        verify(transaction, times(1)).commit(tk);

        // El resumen es público (sin sesión)
        var resumen = json(mvc.perform(get(API + "/pagos/webpay/resultado").param("token", tk)).andExpect(status().isOk()));
        assertEquals("PAGADA", resumen.get("estado").asText());
    }

    @Test void retornoRechazadoDevuelveElStock() throws Exception {
        var p = productoConStock(); long pid = p.get("id").asLong(); int antes = stock(pid);
        String tk = "tok-" + UUID.randomUUID();
        long oid = iniciar(pid, 2, tk).get("idOrden").asLong();
        var rc = respuestaCommit("FAILED", -1, 0, null);
        when(transaction.commit(tk)).thenReturn(rc);
        var r = mvc.perform(get(API + "/pagos/webpay/retorno").param("token_ws", tk)).andExpect(status().isFound());
        assertEquals(FRONT + "/pago-fallido?motivo=rechazado&token=" + tk, ubicacion(r));
        assertEquals("RECHAZADA", orden(oid).get("estado").asText());
        assertEquals(antes, stock(pid));
    }

    @Test void montoDistintoNoSeAprueba() throws Exception {
        var p = productoConStock(); long pid = p.get("id").asLong(); int antes = stock(pid);
        String tk = "tok-" + UUID.randomUUID();
        long oid = iniciar(pid, 1, tk).get("idOrden").asLong();
        var rc = respuestaCommit("AUTHORIZED", 0, 1, "999");
        when(transaction.commit(tk)).thenReturn(rc);
        mvc.perform(get(API + "/pagos/webpay/retorno").param("token_ws", tk)).andExpect(status().isFound());
        assertEquals("RECHAZADA", orden(oid).get("estado").asText());
        assertEquals(antes, stock(pid));
    }

    @Test void errorAlConfirmarRechazaYDevuelveStock() throws Exception {
        var p = productoConStock(); long pid = p.get("id").asLong(); int antes = stock(pid);
        String tk = "tok-" + UUID.randomUUID();
        long oid = iniciar(pid, 1, tk).get("idOrden").asLong();
        when(transaction.commit(tk)).thenThrow(new java.io.IOException("sin conexión"));
        var r = mvc.perform(get(API + "/pagos/webpay/retorno").param("token_ws", tk)).andExpect(status().isFound());
        assertEquals(FRONT + "/pago-fallido?motivo=error&token=" + tk, ubicacion(r));
        assertEquals("RECHAZADA", orden(oid).get("estado").asText());
        assertEquals(antes, stock(pid));
    }

    @Test void clienteQueAnulaEnWebpayDevuelveElStockUnaSolaVez() throws Exception {
        var p = productoConStock(); long pid = p.get("id").asLong(); int antes = stock(pid);
        String tk = "tok-" + UUID.randomUUID();
        long oid = iniciar(pid, 2, tk).get("idOrden").asLong();
        var r = mvc.perform(post(API + "/pagos/webpay/retorno").param("TBK_TOKEN", tk).param("TBK_ORDEN_COMPRA", "GZ-" + oid)).andExpect(status().isFound());
        assertEquals(FRONT + "/pago-fallido?motivo=cancelado&token=" + tk, ubicacion(r));
        assertEquals("RECHAZADA", orden(oid).get("estado").asText());
        assertEquals(antes, stock(pid));
        mvc.perform(post(API + "/pagos/webpay/retorno").param("TBK_TOKEN", tk)).andExpect(status().isFound());
        assertEquals(antes, stock(pid));
    }

    @Test void tiempoAgotadoDejaPendienteYElJobLaExpiraDevolviendoStock() throws Exception {
        var p = productoConStock(); long pid = p.get("id").asLong(); int antes = stock(pid);
        long oid = iniciar(pid, 2, "tok-" + UUID.randomUUID()).get("idOrden").asLong();
        var r = mvc.perform(post(API + "/pagos/webpay/retorno").param("TBK_ORDEN_COMPRA", "GZ-" + oid)).andExpect(status().isFound());
        assertEquals(FRONT + "/pago-fallido?motivo=tiempo-agotado", ubicacion(r));
        assertEquals("PENDIENTE", orden(oid).get("estado").asText());
        assertEquals(antes - 2, stock(pid));
        // Una revisión con un límite en el pasado no la toca; con un límite posterior a su creación, la expira.
        ordenService.expirarPendientes(LocalDateTime.now().minusHours(1));
        assertEquals("PENDIENTE", orden(oid).get("estado").asText());
        ordenService.expirarPendientes(LocalDateTime.now().plusMinutes(1));
        assertEquals("EXPIRADA", orden(oid).get("estado").asText());
        assertEquals(antes, stock(pid));
    }

    @Test void siTransbankNoResponderLiberaElStock() throws Exception {
        var p = productoConStock(); long pid = p.get("id").asLong(); int antes = stock(pid);
        when(transaction.create(anyString(), anyString(), anyDouble(), anyString())).thenThrow(new TransactionCreateException("caído"));
        mvc.perform(post(API + "/pagos/webpay/iniciar").header("Authorization", "Bearer " + tokenCliente())
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(pedido(pid, 1)))).andExpect(status().isConflict());
        assertEquals(antes, stock(pid));
    }

    @Test void stockInsuficienteNoLlegaATransbank() throws Exception {
        var p = productoConStock(); long pid = p.get("id").asLong();
        mvc.perform(post(API + "/pagos/webpay/iniciar").header("Authorization", "Bearer " + tokenCliente())
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(pedido(pid, 99999)))).andExpect(status().isConflict());
        verify(transaction, never()).create(anyString(), anyString(), anyDouble(), anyString());
    }

    @Test void retornoConTokenDesconocidoOSinParametros() throws Exception {
        var r = mvc.perform(get(API + "/pagos/webpay/retorno").param("token_ws", "no-existe")).andExpect(status().isFound());
        assertEquals(FRONT + "/pago-fallido?motivo=invalido", ubicacion(r));
        var r2 = mvc.perform(get(API + "/pagos/webpay/retorno")).andExpect(status().isFound());
        assertEquals(FRONT + "/pago-fallido?motivo=invalido", ubicacion(r2));
        mvc.perform(get(API + "/pagos/webpay/resultado").param("token", "no-existe")).andExpect(status().isNotFound());
    }
}
