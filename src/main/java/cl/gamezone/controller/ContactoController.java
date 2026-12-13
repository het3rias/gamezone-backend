package cl.gamezone.controller;

import cl.gamezone.dto.Dtos.ContactoRequest;
import cl.gamezone.model.MensajeContacto;
import cl.gamezone.service.ContactoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/contacto")
@Tag(name = "Contacto", description = "Mensajes enviados desde el formulario de contacto")
public class ContactoController {
    private final ContactoService contacto;

    public ContactoController(ContactoService contacto) {
        this.contacto = contacto;
    }

    @PostMapping
    @Operation(summary = "Enviar un mensaje (público)")
    public ResponseEntity<MensajeContacto> enviar(@Valid @RequestBody ContactoRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(contacto.guardar(r));
    }

    @GetMapping
    @Operation(summary = "Listar mensajes (ADMIN)")
    public List<MensajeContacto> listar() {
        return contacto.listar();
    }
}
