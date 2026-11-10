package com.proyecto.servicios.service;

import com.proyecto.servicios.model.GenericRequest;
import com.proyecto.servicios.model.pago.AutorizacionNipResponse;
import com.proyecto.servicios.model.pago.CompraHistorialResponse;
import com.proyecto.servicios.model.pago.ComprobantePagoResponse;
import com.proyecto.servicios.model.pago.DetalleCompraRequest;
import com.proyecto.servicios.model.pago.HistorialComprasRequest;
import com.proyecto.servicios.model.pago.RealizarPagoRequest;
import com.proyecto.servicios.model.pago.SolicitarNipTransaccionRequest;

import java.util.List;

public interface PagoServicioService {

    ComprobantePagoResponse realizarPago(
            GenericRequest<RealizarPagoRequest> request,
            Integer usuarioId,
            Integer clienteId
    );

    AutorizacionNipResponse solicitarNipParaPago(
            GenericRequest<SolicitarNipTransaccionRequest> request,
            Integer usuarioId,
            Integer clienteId
    );

    List<CompraHistorialResponse> consultarHistorialComprasExitosas(
            Integer clienteId,
            GenericRequest<HistorialComprasRequest> request
    );

    CompraHistorialResponse consultarDetalleCompra(
            Integer clienteId,
            GenericRequest<DetalleCompraRequest> request
    );
}

