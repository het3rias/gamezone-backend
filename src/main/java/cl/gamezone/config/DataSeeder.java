package cl.gamezone.config;

import cl.gamezone.model.*;
import cl.gamezone.repository.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/** Carga datos iniciales (categorías, productos y usuarios de prueba) si la base está vacía. */
@Component
public class DataSeeder implements CommandLineRunner {
    private final CategoriaRepository categorias;
    private final ProductoRepository productos;
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final ObjectMapper mapper;

    public DataSeeder(CategoriaRepository categorias, ProductoRepository productos, UsuarioRepository usuarios,
                      PasswordEncoder encoder, ObjectMapper mapper) {
        this.categorias = categorias;
        this.productos = productos;
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.mapper = mapper;
    }

    @Override
    public void run(String... args) throws Exception {
        if (categorias.count() == 0) cargarCatalogo();
        if (usuarios.count() == 0) {
            crearUsuario("190110222", "Admin", "GameZone", "admin@duoc.cl", Rol.ADMIN);
            crearUsuario("123456785", "Vera", "Vendedora", "vendedor@duoc.cl", Rol.VENDEDOR);
            crearUsuario("12345670K", "Carlos", "Cliente", "cliente@gmail.com", Rol.CLIENTE);
        }
    }

    private void cargarCatalogo() throws Exception {
        JsonNode raiz = mapper.readTree(new ClassPathResource("seed-productos.json").getInputStream());
        Map<String, Categoria> porNombre = new HashMap<>();
        for (JsonNode n : raiz.get("categorias")) porNombre.put(n.asText(), categorias.save(new Categoria(n.asText())));
        for (JsonNode n : raiz.get("productos")) {
            Producto p = new Producto();
            p.setCodigo(n.get("codigo").asText());
            p.setNombre(n.get("nombre").asText());
            p.setDescripcion(n.get("descripcion").asText());
            p.setPrecio(BigDecimal.valueOf(n.get("precio").asLong()));
            p.setPrecioOferta(n.get("precioOferta").isNull() ? null : BigDecimal.valueOf(n.get("precioOferta").asLong()));
            p.setStock(n.get("stock").asInt());
            p.setStockCritico(n.get("stockCritico").asInt());
            if (n.hasNonNull("imagen")) p.setImagen(n.get("imagen").asText());
            p.setCategoria(porNombre.get(n.get("categoria").asText()));
            productos.save(p);
        }
    }

    private void crearUsuario(String run, String nombre, String apellidos, String correo, Rol rol) {
        Usuario u = new Usuario();
        u.setRun(run);
        u.setNombre(nombre);
        u.setApellidos(apellidos);
        u.setCorreo(correo);
        u.setPassword(encoder.encode("1234"));
        u.setRol(rol);
        u.setRegion("Región Metropolitana de Santiago");
        u.setComuna("Santiago");
        u.setDireccion("Av. Libertador Bernardo O'Higgins 1000");
        usuarios.save(u);
    }
}
