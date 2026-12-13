package cl.gamezone.controller;

import cl.gamezone.dto.Dtos.*;
import cl.gamezone.service.OrdenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/ordenes")
@Tag(name = "Órdenes", description = "Compras: ADMIN y VENDEDOR ven todas; el CLIENTE solo las suyas")
public class OrdenController {
    private final OrdenService ordenes;

    public OrdenController(OrdenService ordenes) {
        this.ordenes = ordenes;
    }

    @GetMapping
    @Operation(summary = "Listar órdenes según el rol")
    public List<OrdenResponse> listar(Authentication a) {
        return ordenes.listar(a.getName());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detalle de una orden")
    public OrdenResponse obtener(@PathVariable Long id, Authentication a) {
        return ordenes.obtener(id, a.getName());
    }

    @PostMapping
    @Operation(summary = "Crear orden (checkout)", description = "Valida stock, descuenta inventario y calcula el total.")
    public ResponseEntity<OrdenResponse> crear(@Valid @RequestBody OrdenRequest r, Authentication a) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ordenes.crear(r, a.getName()));
    }

    @PatchMapping("/{id}/estado")
    @Operation(summary = "Cambiar el estado de una orden (ADMIN)")
    public OrdenResponse estado(@PathVariable Long id, @Valid @RequestBody EstadoRequest r) {
        return ordenes.cambiarEstado(id, r.estado());
    }
}
