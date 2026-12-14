package cl.gamezone.dto;

import cl.gamezone.model.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Todos los DTO de la API agrupados (requests con validaciones y responses). */
public class Dtos {
    private Dtos() {}

    public static final String REGEX_CORREO = "(?i)^[^@\\s]+@(duoc\\.cl|profesor\\.duoc\\.cl|gmail\\.com)$";
    public static final String MSG_CORREO = "Solo se permiten correos @duoc.cl, @profesor.duoc.cl o @gmail.com";

    // ---------- Auth ----------
    public record LoginRequest(
            @NotBlank(message = "El correo es obligatorio") @Size(max = 100, message = "El correo admite máximo 100 caracteres")
            @Pattern(regexp = REGEX_CORREO, message = MSG_CORREO) String correo,
            @NotBlank(message = "La contraseña es obligatoria") String password) {}

    public record RegistroRequest(
            @NotBlank(message = "El RUN es obligatorio") @Pattern(regexp = "(?i)^\\d{6,8}[0-9K]$", message = "El RUN debe ir sin puntos ni guion (7 a 9 caracteres)") String run,
            @NotBlank(message = "El nombre es obligatorio") @Size(max = 50, message = "El nombre admite máximo 50 caracteres") String nombre,
            @NotBlank(message = "Los apellidos son obligatorios") @Size(max = 100, message = "Los apellidos admiten máximo 100 caracteres") String apellidos,
            @NotBlank(message = "El correo es obligatorio") @Size(max = 100, message = "El correo admite máximo 100 caracteres")
            @Pattern(regexp = REGEX_CORREO, message = MSG_CORREO) String correo,
            @NotBlank(message = "La contraseña es obligatoria") @Size(min = 4, max = 10, message = "La contraseña debe tener entre 4 y 10 caracteres") String password,
            LocalDate fechaNacimiento,
            @NotBlank(message = "La región es obligatoria") String region,
            @NotBlank(message = "La comuna es obligatoria") String comuna,
            @NotBlank(message = "La dirección es obligatoria") @Size(max = 300, message = "La dirección admite máximo 300 caracteres") String direccion) {}

    public record RefreshRequest(@NotBlank(message = "El refresh token es obligatorio") String refreshToken) {}

    public record AuthResponse(String token, String refreshToken, UsuarioResponse usuario) {}

    // ---------- Usuarios ----------
    public record UsuarioRequest(
            @NotBlank(message = "El RUN es obligatorio") @Pattern(regexp = "(?i)^\\d{6,8}[0-9K]$", message = "El RUN debe ir sin puntos ni guion (7 a 9 caracteres)") String run,
            @NotBlank(message = "El nombre es obligatorio") @Size(max = 50, message = "El nombre admite máximo 50 caracteres") String nombre,
            @NotBlank(message = "Los apellidos son obligatorios") @Size(max = 100, message = "Los apellidos admiten máximo 100 caracteres") String apellidos,
            @NotBlank(message = "El correo es obligatorio") @Size(max = 100, message = "El correo admite máximo 100 caracteres")
            @Pattern(regexp = REGEX_CORREO, message = MSG_CORREO) String correo,
            @Size(min = 4, max = 10, message = "La contraseña debe tener entre 4 y 10 caracteres") String password,
            LocalDate fechaNacimiento,
            @NotNull(message = "El tipo de usuario es obligatorio") Rol rol,
            @NotBlank(message = "La región es obligatoria") String region,
            @NotBlank(message = "La comuna es obligatoria") String comuna,
            @NotBlank(message = "La dirección es obligatoria") @Size(max = 300, message = "La dirección admite máximo 300 caracteres") String direccion) {}

    public record PerfilRequest(
            @NotBlank(message = "El nombre es obligatorio") @Size(max = 50, message = "El nombre admite máximo 50 caracteres") String nombre,
            @NotBlank(message = "Los apellidos son obligatorios") @Size(max = 100, message = "Los apellidos admiten máximo 100 caracteres") String apellidos,
            @Size(min = 4, max = 10, message = "La contraseña debe tener entre 4 y 10 caracteres") String password,
            LocalDate fechaNacimiento,
            @NotBlank(message = "La región es obligatoria") String region,
            @NotBlank(message = "La comuna es obligatoria") String comuna,
            @NotBlank(message = "La dirección es obligatoria") @Size(max = 300, message = "La dirección admite máximo 300 caracteres") String direccion) {}

    public record UsuarioResponse(Long id, String run, String nombre, String apellidos, String correo,
                                  LocalDate fechaNacimiento, Rol rol, String region, String comuna, String direccion) {
        public static UsuarioResponse de(Usuario u) {
            return new UsuarioResponse(u.getId(), u.getRun(), u.getNombre(), u.getApellidos(), u.getCorreo(),
                    u.getFechaNacimiento(), u.getRol(), u.getRegion(), u.getComuna(), u.getDireccion());
        }
    }

    // ---------- Catálogo ----------
    public record CategoriaRequest(
            @NotBlank(message = "El nombre es obligatorio") @Size(max = 50, message = "El nombre admite máximo 50 caracteres") String nombre) {}

    public record ProductoRequest(
            @NotBlank(message = "El código es obligatorio") @Size(min = 3, message = "El código debe tener al menos 3 caracteres") String codigo,
            @NotBlank(message = "El nombre es obligatorio") @Size(max = 100, message = "El nombre admite máximo 100 caracteres") String nombre,
            @Size(max = 500, message = "La descripción admite máximo 500 caracteres") String descripcion,
            @NotNull(message = "El precio es obligatorio") @DecimalMin(value = "0", message = "El precio no puede ser menor a 0") BigDecimal precio,
            @DecimalMin(value = "0", message = "El precio de oferta no puede ser menor a 0") BigDecimal precioOferta,
            @NotNull(message = "El stock es obligatorio") @Min(value = 0, message = "El stock no puede ser menor a 0") Integer stock,
            @Min(value = 0, message = "El stock crítico no puede ser menor a 0") Integer stockCritico,
            @NotNull(message = "La categoría es obligatoria") Long categoriaId,
            @Size(max = 500, message = "La URL de la imagen admite máximo 500 caracteres") String imagen) {}

    // ---------- Órdenes ----------
    public record ItemRequest(
            @NotNull(message = "El producto es obligatorio") Long productoId,
            @NotNull(message = "La cantidad es obligatoria") @Min(value = 1, message = "La cantidad mínima es 1") Integer cantidad) {}

    /** Datos de pago. metodo = TARJETA o SIMULADO. Si se omite, se usa el pago simulado aprobado. */
    public record PagoRequest(
            @Pattern(regexp = "(?i)^(TARJETA|SIMULADO)$", message = "El método de pago debe ser TARJETA o SIMULADO") String metodo,
            @Pattern(regexp = "(?i)^(APROBADO|RECHAZADO)$", message = "El resultado simulado debe ser APROBADO o RECHAZADO") String resultadoSimulado,
            @Size(max = 25, message = "El número de tarjeta es demasiado largo") String numeroTarjeta,
            @Size(max = 60, message = "El titular admite máximo 60 caracteres") String titular,
            @Size(max = 5, message = "El vencimiento debe tener formato MM/AA") String vencimiento,
            @Size(max = 4, message = "El CVV debe tener 3 o 4 dígitos") String cvv) {}

    /** Respuesta de "iniciar pago con Webpay": el frontend envía al cliente a url con un formulario POST que lleva token_ws. */
    public record IniciarPagoResponse(Long idOrden, String url, String token) {}

    public record GoogleRequest(@NotBlank(message = "La credencial de Google es obligatoria") String credential) {}

    public record OrdenRequest(
            @NotBlank(message = "La dirección es obligatoria") @Size(max = 300, message = "La dirección admite máximo 300 caracteres") String direccion,
            @NotBlank(message = "La región es obligatoria") String region,
            @NotBlank(message = "La comuna es obligatoria") String comuna,
            @NotEmpty(message = "La orden debe tener al menos un producto") List<@Valid ItemRequest> items,
            @Valid PagoRequest pago) {}

    public record EstadoRequest(@NotNull(message = "El estado es obligatorio") EstadoOrden estado) {}

    public record UsuarioResumen(Long id, String nombre, String correo) {}

    public record DetalleResponse(Long productoId, String nombre, Integer cantidad, BigDecimal precioUnitario, BigDecimal subtotal) {}

    public record OrdenResponse(Long id, LocalDateTime fecha, EstadoOrden estado, BigDecimal total, String direccion,
                                String region, String comuna, UsuarioResumen usuario, List<DetalleResponse> detalles,
                                String metodoPago, String referenciaPago, String ordenCompra, String codigoAutorizacion) {
        public static OrdenResponse de(Orden o) {
            return new OrdenResponse(o.getId(), o.getFecha(), o.getEstado(), o.getTotal(), o.getDireccion(), o.getRegion(), o.getComuna(),
                    new UsuarioResumen(o.getUsuario().getId(), o.getUsuario().getNombre() + " " + o.getUsuario().getApellidos(), o.getUsuario().getCorreo()),
                    o.getDetalles().stream().map(d -> new DetalleResponse(d.getProducto().getId(), d.getProducto().getNombre(),
                            d.getCantidad(), d.getPrecioUnitario(), d.subtotal())).toList(),
                    o.getMetodoPago(), o.getReferenciaPago(), o.getOrdenCompra(), o.getCodigoAutorizacion());
        }
    }

    // ---------- Contacto ----------
    public record ContactoRequest(
            @NotBlank(message = "El nombre es obligatorio") @Size(max = 100, message = "El nombre admite máximo 100 caracteres") String nombre,
            @Size(max = 100, message = "El correo admite máximo 100 caracteres") @Pattern(regexp = REGEX_CORREO, message = MSG_CORREO) String correo,
            @NotBlank(message = "El comentario es obligatorio") @Size(max = 500, message = "El comentario admite máximo 500 caracteres") String comentario) {}
}
