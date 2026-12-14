package cl.gamezone.service;

import cl.gamezone.exception.ApiExceptions.BadRequestException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/** Valida un ID token de Google (Google Identity Services) consultando el endpoint oficial tokeninfo. */
@Component
public class GoogleTokenVerifier {
    public record GoogleInfo(String correo, String nombre, String apellidos) {}

    private final String clientId;
    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public GoogleTokenVerifier(@Value("${app.google.client-id:}") String clientId, ObjectMapper mapper) {
        this.clientId = clientId == null ? "" : clientId.trim();
        this.mapper = mapper;
    }

    public GoogleInfo verificar(String idToken) {
        if (clientId.isBlank())
            throw new BadRequestException("El inicio de sesión con Google no está configurado en el servidor (GOOGLE_CLIENT_ID).");
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://oauth2.googleapis.com/tokeninfo?id_token="
                    + URLEncoder.encode(idToken, StandardCharsets.UTF_8))).timeout(Duration.ofSeconds(8)).GET().build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) throw new BadCredentialsException("Token de Google inválido o expirado");
            JsonNode n = mapper.readTree(res.body());
            if (!clientId.equals(n.path("aud").asText())) throw new BadCredentialsException("El token no fue emitido para esta aplicación");
            if (!List.of("accounts.google.com", "https://accounts.google.com").contains(n.path("iss").asText()))
                throw new BadCredentialsException("Emisor del token no válido");
            if (!"true".equalsIgnoreCase(n.path("email_verified").asText())) throw new BadCredentialsException("El correo de Google no está verificado");
            String correo = n.path("email").asText();
            String nombre = n.path("given_name").asText(n.path("name").asText("Usuario"));
            String apellidos = n.path("family_name").asText("Google");
            return new GoogleInfo(correo, nombre, apellidos);
        } catch (BadCredentialsException | BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("No se pudo validar el token con Google. Intenta nuevamente.");
        }
    }
}
