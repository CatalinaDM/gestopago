package com.proyecto.servicios.service;

import com.proyecto.servicios.model.pago.ComprobantePagoResponse;

public interface EmailService {
    void enviarCodigo2fa(String correoDestino, String codigoOtp);
    void enviarComprobantePago(String correoDestino, ComprobantePagoResponse comprobante);
}


