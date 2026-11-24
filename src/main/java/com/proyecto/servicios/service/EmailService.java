package com.proyecto.servicios.service;

public interface EmailService {
    void enviarCodigo2fa(String correoDestino, String codigoOtp);
}

