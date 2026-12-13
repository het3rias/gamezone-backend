package cl.gamezone;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Pruebas de integración de la API REST completa (H2 en memoria, datos del DataSeeder). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    private static final String API = "/api/v1";

    private JsonNode json(ResultActions r) throws Exception {
        return mapper.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private ResultActions peticion(String url, String token, Object body) throws Exception {
        var b = post(url).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
        if (token != null) b.header("Authorization", "Bearer " + token);
        return mvc.perform(b);
    }

    private String login(String correo) throws Exception {
        return json(peticion(API + "/auth/login", null, java.util.Map.of("correo", correo, "password", "1234")).andExpect(status().isOk())).get("token").asText();
    }

    private java.util.Map<String, Object> producto(String codigo, Object categoriaId) {
        var m = new java.util.HashMap<String, Object>();
        m.put("codigo", codigo); m.put("nombre", "Juego " + codigo); m.put("descripcion", "desc");
        m.put("precio", 10000); m.put("precioOferta", 8000); m.put("stock", 5); m.put("stockCritico", 2); m.put("categoriaId", categoriaId);
        return m;
    }

    // ---------- Autenticación ----------
    @Test @Order(1) void loginCorrectoEntregaTokens() throws Exception {
        var r = json(peticion(API + "/auth/login", null, java.util.Map.of("correo", "admin@duoc.cl", "password", "1234")).andExpect(status().isOk()));
        org.junit.jupiter.api.Assertions.assertFalse(r.get("token").asText().isBlank());
        org.junit.jupiter.api.Assertions.assertFalse(r.get("refreshToken").asText().isBlank());
        org.junit.jupiter.api.Assertions.assertEquals("ADMIN", r.get("usuario").get("rol").asText());
        org.junit.jupiter.api.Assertions.assertFalse(r.get("usuario").has("password"));
    }

    @Test @Order(2) void loginConClaveIncorrectaDevuelve401() throws Exception {
        peticion(API + "/auth/login", null, java.util.Map.of("correo", "admin@duoc.cl", "password", "mala")).andExpect(status().isUnauthorized());
    }

    @Test @Order(3) void loginConDominioNoPermitidoDevuelve400() throws Exception {
        peticion(API + "/auth/login", null, java.util.Map.of("correo", "x@hotmail.com", "password", "1234"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.correo", containsString("@duoc.cl")));
    }

    @Test @Order(4) void refreshRenuevaLosTokens() throws Exception {
        var login = json(peticion(API + "/auth/login", null, java.util.Map.of("correo", "cliente@gmail.com", "password", "1234")));
        var r = json(peticion(API + "/auth/refresh", null, java.util.Map.of("refreshToken", login.get("refreshToken").asText())).andExpect(status().isOk()));
        mvc.perform(get(API + "/auth/me").header("Authorization", "Bearer " + r.get("token").asText()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.correo").value("cliente@gmail.com"));
    }

    @Test @Order(5) void refreshInvalidoDevuelve401YAccessTokenNoSirveComoRefresh() throws Exception {
        peticion(API + "/auth/refresh", null, java.util.Map.of("refreshToken", "basura")).andExpect(status().isUnauthorized());
        peticion(API + "/auth/refresh", null, java.util.Map.of("refreshToken", login("cliente@gmail.com"))).andExpect(status().isUnauthorized());
    }

    @Test @Order(6) void recursoProtegidoSinTokenDevuelve401() throws Exception {
        mvc.perform(get(API + "/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get(API + "/ordenes").header("Authorization", "Bearer token-falso")).andExpect(status().isUnauthorized());
    }

    @Test @Order(7) void registroCreaClienteYValidaRunYDuplicados() throws Exception {
        var body = new java.util.HashMap<String, Object>(java.util.Map.of("run", "11111111K", "nombre", "Ana", "apellidos", "Soto", "correo", "ana@duoc.cl",
                "password", "abcd", "region", "Tarapacá", "comuna", "Iquique", "direccion", "Calle 1"));
        peticion(API + "/auth/registro", null, body).andExpect(status().isBadRequest()); // RUN inválido
        body.put("run", "190110222");
        peticion(API + "/auth/registro", null, body).andExpect(status().isConflict());   // RUN ya existe (admin)
        body.put("run", "11111111-"); // formato inválido
        peticion(API + "/auth/registro", null, body).andExpect(status().isBadRequest());
        body.put("run", "111111111"); // 11111111 -> dv 1
        var r = json(peticion(API + "/auth/registro", null, body).andExpect(status().isCreated()));
        org.junit.jupiter.api.Assertions.assertEquals("CLIENTE", r.get("usuario").get("rol").asText());
        peticion(API + "/auth/registro", null, body).andExpect(status().isConflict()); // correo duplicado
    }

    @Test @Order(8) void registroValidaLargoDeContrasena() throws Exception {
        peticion(API + "/auth/registro", null, java.util.Map.of("run", "123456785", "nombre", "A", "apellidos", "B", "correo", "b@duoc.cl",
                "password", "12", "region", "r", "comuna", "c", "direccion", "d"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.password", containsString("entre 4 y 10")));
    }

    // ---------- Catálogo ----------
    @Test @Order(10) void catalogoEsPublico() throws Exception {
        mvc.perform(get(API + "/productos")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(20)));
        mvc.perform(get(API + "/categorias")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(10)));
        mvc.perform(get(API + "/productos/999999")).andExpect(status().isNotFound());
    }

    @Test @Order(11) void soloAdminPuedeCrearProductos() throws Exception {
        peticion(API + "/productos", null, producto("TST001", 1)).andExpect(status().isUnauthorized());
        peticion(API + "/productos", login("cliente@gmail.com"), producto("TST001", 1)).andExpect(status().isForbidden());
        peticion(API + "/productos", login("vendedor@duoc.cl"), producto("TST001", 1)).andExpect(status().isForbidden());
    }

    @Test @Order(12) void crudCompletoDeProductoComoAdmin() throws Exception {
        String admin = login("admin@duoc.cl");
        long catId = json(mvc.perform(get(API + "/categorias"))).get(0).get("id").asLong();
        var creado = json(peticion(API + "/productos", admin, producto("TST002", catId)).andExpect(status().isCreated()));
        long id = creado.get("id").asLong();
        peticion(API + "/productos", admin, producto("TST002", catId)).andExpect(status().isConflict());

        var edit = producto("TST002", catId);
        edit.put("nombre", "Nombre editado");
        mvc.perform(put(API + "/productos/" + id).header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(edit)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Nombre editado"));
        mvc.perform(get(API + "/productos/" + id)).andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Nombre editado"));
        mvc.perform(delete(API + "/productos/" + id).header("Authorization", "Bearer " + admin)).andExpect(status().isNoContent());
        mvc.perform(get(API + "/productos/" + id)).andExpect(status().isNotFound());
    }

    @Test @Order(13) void validaReglasDelProducto() throws Exception {
        String admin = login("admin@duoc.cl");
        var m = producto("ab", 1);          // código < 3
        m.put("precio", -5);                // precio negativo
        m.put("stock", -1);                 // stock negativo
        peticion(API + "/productos", admin, m).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles.codigo").exists()).andExpect(jsonPath("$.detalles.precio").exists()).andExpect(jsonPath("$.detalles.stock").exists());
        var oferta = producto("TST003", 1);
        oferta.put("precioOferta", 20000);  // oferta mayor al precio
        peticion(API + "/productos", admin, oferta).andExpect(status().isBadRequest());
        peticion(API + "/productos", admin, producto("TST004", 999999)).andExpect(status().isNotFound()); // categoría inexistente
    }

    @Test @Order(14) void crudDeCategoriasYRestriccionConProductos() throws Exception {
        String admin = login("admin@duoc.cl");
        var c = json(peticion(API + "/categorias", admin, java.util.Map.of("nombre", "Categoria Test")).andExpect(status().isCreated()));
        peticion(API + "/categorias", admin, java.util.Map.of("nombre", "categoria test")).andExpect(status().isConflict());
        long id = c.get("id").asLong();
        mvc.perform(put(API + "/categorias/" + id).header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Categoria Editada\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Categoria Editada"));
        mvc.perform(delete(API + "/categorias/" + id).header("Authorization", "Bearer " + admin)).andExpect(status().isNoContent());
        long conProductos = json(mvc.perform(get(API + "/categorias"))).get(0).get("id").asLong();
        mvc.perform(delete(API + "/categorias/" + conProductos).header("Authorization", "Bearer " + admin)).andExpect(status().isConflict());
    }

    // ---------- Usuarios (solo ADMIN) ----------
    @Test @Order(20) void usuariosSoloParaAdmin() throws Exception {
        mvc.perform(get(API + "/usuarios").header("Authorization", "Bearer " + login("vendedor@duoc.cl"))).andExpect(status().isForbidden());
        mvc.perform(get(API + "/usuarios").header("Authorization", "Bearer " + login("cliente@gmail.com"))).andExpect(status().isForbidden());
        mvc.perform(get(API + "/usuarios").header("Authorization", "Bearer " + login("admin@duoc.cl")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].password").doesNotExist());
    }

    @Test @Order(21) void adminCreaEditaYEliminaUsuarios() throws Exception {
        String admin = login("admin@duoc.cl");
        var body = new java.util.HashMap<String, Object>(java.util.Map.of("run", "180000003", "nombre", "Vic", "apellidos", "Vend", "correo", "vic@profesor.duoc.cl",
                "password", "1234", "rol", "VENDEDOR", "region", "Tarapacá", "comuna", "Iquique", "direccion", "Calle 9"));
        var creado = json(peticion(API + "/usuarios", admin, body).andExpect(status().isCreated()).andExpect(jsonPath("$.rol").value("VENDEDOR")));
        long id = creado.get("id").asLong();
        peticion(API + "/usuarios", admin, body).andExpect(status().isConflict());
        body.put("nombre", "Victoria");
        body.remove("password"); // en edición la contraseña es opcional
        mvc.perform(put(API + "/usuarios/" + id).header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Victoria"));
        mvc.perform(delete(API + "/usuarios/" + id).header("Authorization", "Bearer " + admin)).andExpect(status().isNoContent());
        mvc.perform(get(API + "/usuarios/" + id).header("Authorization", "Bearer " + admin)).andExpect(status().isNotFound());
    }

    @Test @Order(22) void adminNoPuedeEliminarseASiMismo() throws Exception {
        String admin = login("admin@duoc.cl");
        long adminId = json(mvc.perform(get(API + "/auth/me").header("Authorization", "Bearer " + admin))).get("id").asLong();
        mvc.perform(delete(API + "/usuarios/" + adminId).header("Authorization", "Bearer " + admin)).andExpect(status().isConflict());
    }

    @Test @Order(23) void perfilPermiteActualizarDatosPropios() throws Exception {
        String t = login("cliente@gmail.com");
        mvc.perform(put(API + "/auth/me").header("Authorization", "Bearer " + t).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Carlos2\",\"apellidos\":\"Cliente\",\"region\":\"Tarapacá\",\"comuna\":\"Iquique\",\"direccion\":\"Nueva 123\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Carlos2")).andExpect(jsonPath("$.correo").value("cliente@gmail.com"));
    }

    // ---------- Órdenes ----------
    @Test @Order(30) void checkoutDescuentaStockYCalculaTotal() throws Exception {
        String cli = login("cliente@gmail.com");
        var p = json(mvc.perform(get(API + "/productos"))).get(0);
        long id = p.get("id").asLong();
        int stock = p.get("stock").asInt();
        double unit = p.get("precioOferta").isNull() ? p.get("precio").asDouble() : p.get("precioOferta").asDouble();
        var orden = json(peticion(API + "/ordenes", cli, java.util.Map.of("direccion", "Calle 1", "region", "Tarapacá", "comuna", "Iquique",
                "items", java.util.List.of(java.util.Map.of("productoId", id, "cantidad", 2)))).andExpect(status().isCreated()));
        org.junit.jupiter.api.Assertions.assertEquals(unit * 2, orden.get("total").asDouble(), 0.01);
        org.junit.jupiter.api.Assertions.assertEquals("PAGADA", orden.get("estado").asText());
        mvc.perform(get(API + "/productos/" + id)).andExpect(jsonPath("$.stock").value(stock - 2));
    }

    @Test @Order(31) void checkoutRechazaStockInsuficiente() throws Exception {
        String cli = login("cliente@gmail.com");
        long id = json(mvc.perform(get(API + "/productos"))).get(1).get("id").asLong();
        peticion(API + "/ordenes", cli, java.util.Map.of("direccion", "Calle 1", "region", "Tarapacá", "comuna", "Iquique",
                "items", java.util.List.of(java.util.Map.of("productoId", id, "cantidad", 9999))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString("Stock insuficiente")));
    }

    @Test @Order(32) void checkoutExigeSesionYItems() throws Exception {
        peticion(API + "/ordenes", null, java.util.Map.of("direccion", "x", "region", "r", "comuna", "c", "items", java.util.List.of())).andExpect(status().isUnauthorized());
        peticion(API + "/ordenes", login("cliente@gmail.com"), java.util.Map.of("direccion", "x", "region", "r", "comuna", "c", "items", java.util.List.of())).andExpect(status().isBadRequest());
    }

    @Test @Order(33) void clienteVeSoloSusOrdenesYVendedorTodas() throws Exception {
        String vend = login("vendedor@duoc.cl");
        String cli = login("cliente@gmail.com");
        long idProd = json(mvc.perform(get(API + "/productos"))).get(2).get("id").asLong();
        // el vendedor también puede comprar (es un usuario autenticado)
        var ordenVend = json(peticion(API + "/ordenes", vend, java.util.Map.of("direccion", "x", "region", "r", "comuna", "c",
                "items", java.util.List.of(java.util.Map.of("productoId", idProd, "cantidad", 1)))).andExpect(status().isCreated()));
        mvc.perform(get(API + "/ordenes").header("Authorization", "Bearer " + cli))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].usuario.correo", everyItem(is("cliente@gmail.com"))));
        mvc.perform(get(API + "/ordenes").header("Authorization", "Bearer " + vend))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()", greaterThanOrEqualTo(2)));
        mvc.perform(get(API + "/ordenes/" + ordenVend.get("id").asLong()).header("Authorization", "Bearer " + cli)).andExpect(status().isForbidden());
        mvc.perform(get(API + "/ordenes/" + ordenVend.get("id").asLong()).header("Authorization", "Bearer " + vend)).andExpect(status().isOk());
    }

    @Test @Order(34) void soloAdminCambiaEstadoYCancelarDevuelveStock() throws Exception {
        String cli = login("cliente@gmail.com");
        String admin = login("admin@duoc.cl");
        var p = json(mvc.perform(get(API + "/productos"))).get(3);
        long id = p.get("id").asLong();
        int stock = p.get("stock").asInt();
        var orden = json(peticion(API + "/ordenes", cli, java.util.Map.of("direccion", "x", "region", "r", "comuna", "c",
                "items", java.util.List.of(java.util.Map.of("productoId", id, "cantidad", 1)))).andExpect(status().isCreated()));
        long oid = orden.get("id").asLong();
        mvc.perform(patch(API + "/ordenes/" + oid + "/estado").header("Authorization", "Bearer " + cli).contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"ENVIADA\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch(API + "/ordenes/" + oid + "/estado").header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"ENVIADA\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ENVIADA"));
        mvc.perform(patch(API + "/ordenes/" + oid + "/estado").header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"CANCELADA\"}"))
                .andExpect(status().isOk());
        mvc.perform(get(API + "/productos/" + id)).andExpect(jsonPath("$.stock").value(stock));
        mvc.perform(patch(API + "/ordenes/" + oid + "/estado").header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"PAGADA\"}"))
                .andExpect(status().isConflict());
    }

    // ---------- Contacto y Swagger ----------
    @Test @Order(40) void contactoPublicoYListadoSoloAdmin() throws Exception {
        peticion(API + "/contacto", null, java.util.Map.of("nombre", "Ana", "correo", "ana@gmail.com", "comentario", "Hola")).andExpect(status().isCreated());
        peticion(API + "/contacto", null, java.util.Map.of("nombre", "", "correo", "x@hotmail.com", "comentario", "a".repeat(501))).andExpect(status().isBadRequest());
        mvc.perform(get(API + "/contacto")).andExpect(status().isUnauthorized());
        mvc.perform(get(API + "/contacto").header("Authorization", "Bearer " + login("cliente@gmail.com"))).andExpect(status().isForbidden());
        mvc.perform(get(API + "/contacto").header("Authorization", "Bearer " + login("admin@duoc.cl"))).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test @Order(41) void swaggerYOpenApiDisponibles() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/productos']").exists())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test @Order(42) void corsPermiteElOrigenDelFrontend() throws Exception {
        mvc.perform(options(API + "/productos").header("Origin", "http://localhost:5173").header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
