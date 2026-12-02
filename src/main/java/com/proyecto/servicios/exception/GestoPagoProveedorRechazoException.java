package com.proyecto.servicios.exception;

import com.proyecto.servicios.enums.ErrorCode;
import com.proyecto.servicios.model.pago.ComprobantePagoResponse;
import lombok.Getter;

@Getter
public class GestoPagoProveedorRechazoException extends BusinessException {

    private final String codigoProveedor;
    private final String numAutorizacionProveedor;
    private ComprobantePagoResponse comprobante;

    public GestoPagoProveedorRechazoException(String codigoProveedor, String mensajeProveedor) {
        this(codigoProveedor, mensajeProveedor, (String) null);
    }

    public GestoPagoProveedorRechazoException(String codigoProveedor, String mensajeProveedor, String numAutorizacionProveedor) {
        super(ErrorCode.GESTOPAGO_RECHAZO_PROVEEDOR,
                mensajeProveedor != null && !mensajeProveedor.isBlank()
                        ? "Rechazado por GestoPago [código " + codigoProveedor + "]: " + mensajeProveedor + " (Tu saldo fue reembolsado automáticamente)"
                        : ErrorCode.GESTOPAGO_RECHAZO_PROVEEDOR.getMessage());
        this.codigoProveedor = codigoProveedor;
        this.numAutorizacionProveedor = numAutorizacionProveedor;
    }

    public GestoPagoProveedorRechazoException(String codigoProveedor, String mensajeProveedor, ComprobantePagoResponse comprobante) {
        this(codigoProveedor, mensajeProveedor, comprobante != null ? comprobante.getNumAutorizacion() : null);
        this.comprobante = comprobante;
    }
}


