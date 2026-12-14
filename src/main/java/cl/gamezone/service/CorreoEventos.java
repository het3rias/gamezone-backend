package cl.gamezone.service;

import cl.gamezone.dto.Dtos.OrdenResponse;

/** Eventos que disparan correos. Se envían solo cuando la transacción que los originó se confirmó (commit). */
public final class CorreoEventos {
    private CorreoEventos() {}

    public record UsuarioRegistrado(String nombre, String correo) {}

    public record CompraPagada(OrdenResponse orden) {}
}
