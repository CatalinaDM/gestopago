package com.proyecto.servicios.service;

import com.proyecto.servicios.model.auth.EstadoSesionResponse;
import com.proyecto.servicios.model.auth.LoginRequest;
import com.proyecto.servicios.model.auth.LoginResponse;
import com.proyecto.servicios.model.auth.Verificar2faRequest;

public interface AuthService {

    LoginResponse login(LoginRequest request);

    LoginResponse verificar2fa(Verificar2faRequest request);

    LoginResponse reenviar2fa(String correo, String plataforma);

    void cerrarSesion(Integer usuarioId);

    EstadoSesionResponse obtenerEstadoSesion(Integer usuarioId, String sessionId);
}
