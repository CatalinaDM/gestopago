package com.proyecto.servicios.exception;

import org.springframework.http.HttpStatus;

public class UsuarioInactivoException extends ClienteException {

    public UsuarioInactivoException(String correo) {
        super("AUTH-002", "Tu cuenta (" + correo + ") se encuentra desactivada o suspendida. Favor de ponerse en contacto con el administrador.", HttpStatus.FORBIDDEN);
    }

    public UsuarioInactivoException(String codigo, String mensaje) {
        super(codigo, mensaje, HttpStatus.FORBIDDEN);
    }
}
