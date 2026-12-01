package com.proyecto.servicios.exception;

import com.proyecto.servicios.enums.ErrorCode;
import com.proyecto.servicios.model.pago.ComprobantePagoResponse;

public class SaldoInsuficienteException extends ClienteException {

    private final ComprobantePagoResponse comprobante;

    public SaldoInsuficienteException() {
        super(ErrorCode.SALDO_INSUFICIENTE);
        this.comprobante = null;
    }

    public SaldoInsuficienteException(String detalle) {
        super(ErrorCode.SALDO_INSUFICIENTE, detalle);
        this.comprobante = null;
    }

    public SaldoInsuficienteException(String detalle, ComprobantePagoResponse comprobante) {
        super(ErrorCode.SALDO_INSUFICIENTE, detalle);
        this.comprobante = comprobante;
    }

    public ComprobantePagoResponse getComprobante() {
        return comprobante;
    }
}

