package cl.gamezone.config;

import cl.gamezone.security.JwtAuthFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;
import java.util.Map;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {
    private static final String API = "/api/v1";

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtAuthFilter jwtFilter, ObjectMapper mapper) throws Exception {
        http
            .csrf(c -> c.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(API + "/auth/login", API + "/auth/registro", API + "/auth/refresh", API + "/auth/google").permitAll()
                .requestMatchers(HttpMethod.GET, API + "/productos/**", API + "/categorias/**").permitAll()
                .requestMatchers(HttpMethod.POST, API + "/contacto").permitAll()
                // Webpay: el retorno lo visita el navegador del cliente y el resultado se consulta por token (largo e inadivinable).
                // Iniciar el pago sí exige sesión.
                .requestMatchers(API + "/pagos/webpay/retorno").permitAll()
                .requestMatchers(HttpMethod.GET, API + "/pagos/webpay/resultado").permitAll()
                .requestMatchers(API + "/contacto/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, API + "/productos/**", API + "/categorias/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, API + "/productos/**", API + "/categorias/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, API + "/productos/**", API + "/categorias/**").hasRole("ADMIN")
                .requestMatchers(API + "/usuarios/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PATCH, API + "/ordenes/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> escribir(res, mapper, 401, "Debes iniciar sesión para acceder a este recurso."))
                .accessDeniedHandler((req, res, ex) -> escribir(res, mapper, 403, "No tienes permisos para realizar esta acción.")))
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private void escribir(jakarta.servlet.http.HttpServletResponse res, ObjectMapper mapper, int status, String mensaje) throws java.io.IOException {
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        mapper.writeValue(res.getWriter(), Map.of("status", status, "mensaje", mensaje));
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.origins:http://localhost:5173}") String origenes) {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(List.of((origenes == null ? "http://localhost:5173" : origenes).split(",")));
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("*"));
        UrlBasedCorsConfigurationSource src = new UrlBasedCorsConfigurationSource();
        src.registerCorsConfiguration("/**", cfg);
        return src;
    }
}
