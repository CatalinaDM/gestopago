package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.cliente.Cuenta;
import com.proyecto.servicios.entity.gestopago.GestoPagoProducto;
import com.proyecto.servicios.entity.pago.TransaccionPago;
import com.proyecto.servicios.entity.usuario.Usuario;
import com.proyecto.servicios.enums.ErrorCode;
import com.proyecto.servicios.enums.EstadoTransaccion;
import com.proyecto.servicios.enums.ModoCaptura;
import com.proyecto.servicios.exception.AccesoDenegadoException;
import com.proyecto.servicios.exception.CuentaInactivaException;
import com.proyecto.servicios.exception.CuentaNoEncontradaException;
import com.proyecto.servicios.exception.GestoPagoProveedorRechazoException;
import com.proyecto.servicios.exception.GestoPagoTimeoutException;
import com.proyecto.servicios.exception.SaldoInsuficienteException;
import com.proyecto.servicios.exception.UsuarioInactivoException;
import com.proyecto.servicios.exception.UsuarioNoEncontradoException;
import com.proyecto.servicios.exception.ValidacionException;
import com.proyecto.servicios.mapper.TransaccionPagoMapper;
import com.proyecto.servicios.model.GenericRequest;
import com.proyecto.servicios.model.gestopago.GestoPagoSendTxPayload;
import com.proyecto.servicios.model.gestopago.GestoPagoSendTxXmlResponse;
import com.proyecto.servicios.model.pago.CalculoOperacionPago;
import com.proyecto.servicios.model.pago.CompraHistorialResponse;
import com.proyecto.servicios.model.pago.ComprobantePagoResponse;
import com.proyecto.servicios.model.pago.DetalleCompraRequest;
import com.proyecto.servicios.model.pago.HistorialComprasRequest;
import com.proyecto.servicios.model.pago.RealizarPagoRequest;
import com.proyecto.servicios.repositorys.cliente.CuentaRepository;
import com.proyecto.servicios.repositorys.pago.TransaccionPagoRepository;
import com.proyecto.servicios.repositorys.usuario.UsuarioRepository;
import com.proyecto.servicios.service.AutorizacionTransaccionService;
import com.proyecto.servicios.service.CatalogoConsultaService;
import com.proyecto.servicios.service.EmailService;
import com.proyecto.servicios.service.GestoPagoIntegrationService;
import com.proyecto.servicios.service.PagoServicioService;
import com.proyecto.servicios.service.PagoTransaccionHelper;
import com.proyecto.servicios.service.pago.strategy.PagoPayloadStrategy;
import com.proyecto.servicios.service.pago.strategy.PagoReferenciaPayloadStrategy;
import com.proyecto.servicios.service.pago.strategy.PayloadFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

@Service
@Slf4j
public class PagoServicioServiceImpl implements PagoServicioService {

    private static final String CARACTERES_UPC = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final int LONGITUD_UPC = 10;
    private static final ZoneId ZONA_MEXICO = ZoneId.of("America/Mexico_City");
    private static final DateTimeFormatter FORMATO_HORA_LOCAL = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UsuarioRepository usuarioRepository;
    private final CuentaRepository cuentaRepository;
    private final TransaccionPagoRepository transaccionPagoRepository;
    private final CatalogoConsultaService catalogoConsultaService;
    private final AutorizacionTransaccionService autorizacionTransaccionService;
    private final PayloadFactory payloadFactory;
    private final PagoTransaccionHelper pagoTransaccionHelper;
    private final GestoPagoIntegrationService gestoPagoIntegrationService;
    private final TransaccionPagoMapper transaccionPagoMapper;
    private final EmailService emailService;

    @Value("${gestopago.tx.unidad:083}")
    private String unidadConfigurada = "083";

    @Value("${gestopago.tx.validar-referencia-previa:false}")
    private boolean validarReferenciaPrevia = false;

    @Autowired
    public PagoServicioServiceImpl(
            UsuarioRepository usuarioRepository,
            CuentaRepository cuentaRepository,
            TransaccionPagoRepository transaccionPagoRepository,
            CatalogoConsultaService catalogoConsultaService,
            AutorizacionTransaccionService autorizacionTransaccionService,
            PayloadFactory payloadFactory,
            PagoTransaccionHelper pagoTransaccionHelper,
            GestoPagoIntegrationService gestoPagoIntegrationService,
            TransaccionPagoMapper transaccionPagoMapper,
            @Autowired(required = false) EmailService emailService) {
        this.usuarioRepository = usuarioRepository;
        this.cuentaRepository = cuentaRepository;
        this.transaccionPagoRepository = transaccionPagoRepository;
        this.catalogoConsultaService = catalogoConsultaService;
        this.autorizacionTransaccionService = autorizacionTransaccionService;
        this.payloadFactory = payloadFactory;
        this.pagoTransaccionHelper = pagoTransaccionHelper;
        this.gestoPagoIntegrationService = gestoPagoIntegrationService;
        this.transaccionPagoMapper = transaccionPagoMapper;
        this.emailService = emailService;
    }

    public PagoServicioServiceImpl(
            UsuarioRepository usuarioRepository,
            CuentaRepository cuentaRepository,
            TransaccionPagoRepository transaccionPagoRepository,
            CatalogoConsultaService catalogoConsultaService,
            AutorizacionTransaccionService autorizacionTransaccionService,
            PayloadFactory payloadFactory,
            PagoTransaccionHelper pagoTransaccionHelper,
            GestoPagoIntegrationService gestoPagoIntegrationService,
            TransaccionPagoMapper transaccionPagoMapper) {
        this(usuarioRepository, cuentaRepository, transaccionPagoRepository, catalogoConsultaService,
                autorizacionTransaccionService, payloadFactory, pagoTransaccionHelper,
                gestoPagoIntegrationService, transaccionPagoMapper, null);
    }

    @Override
    public ComprobantePagoResponse realizarPago(
            GenericRequest<RealizarPagoRequest> genericRequest,
            Integer usuarioId,
            Integer clienteId) {

        if (genericRequest == null || genericRequest.getDatos() == null) {
            throw new ValidacionException("VALIDACION-001", "Los datos de la petición de pago son obligatorios");
        }
        RealizarPagoRequest request = genericRequest.getDatos();

        // 1. Validar que JWT corresponda a un usuario y cliente activos
        validarUsuarioYClienteActivos(usuarioId, clienteId);
        Usuario usuario = usuarioRepository.findById(usuarioId).orElse(null);
        String correoUsuario = usuario != null ? usuario.getCorreo() : null;

        // 2. Validar que numeroCuenta pertenezca al usuario autenticado y esté ACTIVA
        String numeroCuenta = request.getNumeroCuenta().trim();
        validarCuentaActivaYPropiedad(numeroCuenta, clienteId);

        // 3. Validar que el producto exista en el catálogo local y sea soportado
        GestoPagoProducto productoCatalogo = catalogoConsultaService.obtenerProductoSoportadoPorId(request.getIdProducto());

        // 4. Validar formato de teléfono/referencia/monto según el modo de captura (Strategy/Factory)
        String upc = generarUpcUnico();
        String horaLocal = ZonedDateTime.now(ZONA_MEXICO).format(FORMATO_HORA_LOCAL);
        String unidadEfectiva = obtenerUnidadNormalizada();
        PagoPayloadStrategy estrategia = payloadFactory.obtenerEstrategia(productoCatalogo.getModoCaptura());
        CalculoOperacionPago calculo = estrategia.construirYValidar(
                productoCatalogo,
                request,
                upc,
                horaLocal,
                unidadEfectiva
        );

        // 5. Validar PIN transaccional antes de tocar el saldo
        autorizacionTransaccionService.validarAutorizacion(usuarioId, request.getPin());

        // E (Opcional, detrás de flag): Validación previa de referencia con producto tipoFront 4 si está disponible
        ejecutarValidacionPreviaReferenciaSiAplica(productoCatalogo, calculo, horaLocal);

        TransaccionPago transaccionPendiente;
        try {
            transaccionPendiente = pagoTransaccionHelper.reservarSaldoYCrearPendiente(
                    numeroCuenta,
                    clienteId,
                    productoCatalogo,
                    calculo,
                    upc
            );
        } catch (SaldoInsuficienteException saldoEx) {
            String motivoSaldo = saldoEx.getMessage() != null && !saldoEx.getMessage().isBlank()
                    ? saldoEx.getMessage()
                    : "Saldo insuficiente en la cuenta para cubrir el monto total.";
            TransaccionPago transaccionRechazada = pagoTransaccionHelper.registrarTransaccionRechazadaSinCargo(
                    numeroCuenta,
                    productoCatalogo,
                    calculo,
                    upc,
                    "SALDO_INSUF",
                    motivoSaldo
            );
            ComprobantePagoResponse comprobanteRechazado = transaccionRechazada != null
                    ? transaccionPagoMapper.toComprobanteResponse(
                            transaccionRechazada,
                            productoCatalogo,
                            numeroCuenta,
                            transaccionRechazada.getCuenta() != null ? transaccionRechazada.getCuenta().getSaldo() : null,
                            motivoSaldo
                    )
                    : ComprobantePagoResponse.builder()
                            .upc(upc)
                            .numeroCuenta(numeroCuenta)
                            .idServicio(productoCatalogo.getIdServicio())
                            .idProducto(productoCatalogo.getIdProducto())
                            .servicio(productoCatalogo.getServicio())
                            .producto(productoCatalogo.getProducto())
                            .telefono(calculo.getTelefonoEnviado())
                            .referencia(calculo.getReferenciaEnviada())
                            .monto(calculo.getMonto())
                            .comision(calculo.getComision())
                            .totalCobrado(calculo.getTotalCobrado())
                            .estado(EstadoTransaccion.FALLIDA)
                            .leyenda(productoCatalogo.getLegend())
                            .fechaOperacion(java.time.LocalDateTime.now())
                            .build();
            comprobanteRechazado.setEstado(EstadoTransaccion.FALLIDA);
            comprobanteRechazado.setNumAutorizacion(null);
            comprobanteRechazado.setCodigo(-1);
            comprobanteRechazado.setMensaje(motivoSaldo);
            if ((comprobanteRechazado.getLeyenda() == null || comprobanteRechazado.getLeyenda().isBlank())
                    && productoCatalogo.getLegend() != null) {
                comprobanteRechazado.setLeyenda(productoCatalogo.getLegend());
            }

            if (emailService != null && correoUsuario != null && !correoUsuario.isBlank()) {
                try {
                    emailService.enviarComprobantePago(correoUsuario, comprobanteRechazado);
                } catch (Exception e) {
                    log.warn("No se pudo enviar el correo de saldo insuficiente a {}: {}", correoUsuario, e.getMessage());
                }
            }

            throw new SaldoInsuficienteException(motivoSaldo, comprobanteRechazado);
        }

        // Llamada a GestoPago FUERA de la transacción de base de datos
        GestoPagoSendTxXmlResponse xmlResponse;
        try {
            xmlResponse = gestoPagoIntegrationService.enviarTransaccion(calculo.getPayload());
        } catch (GestoPagoTimeoutException timeoutEx) {
            // Fallo de red / internet / tiempo de espera -> FALLIDA + reembolso automático para nunca descontar dinero sin confirmación
            String mensajeAmigable = "No fue posible conectar con el proveedor en este momento. Intenta nuevamente más tarde.";
            TransaccionPago transaccionFallida = pagoTransaccionHelper.reversarTransaccionFallida(
                    transaccionPendiente.getId(),
                    numeroCuenta,
                    "TIMEOUT",
                    mensajeAmigable
            );

            ComprobantePagoResponse comprobanteRechazado = transaccionPagoMapper.toComprobanteResponse(
                    transaccionFallida,
                    productoCatalogo,
                    numeroCuenta,
                    transaccionFallida.getCuenta().getSaldo(),
                    mensajeAmigable
            );
            comprobanteRechazado.setEstado(EstadoTransaccion.FALLIDA);
            comprobanteRechazado.setNumAutorizacion(null);
            comprobanteRechazado.setCodigo(-1);
            comprobanteRechazado.setMensaje(mensajeAmigable);

            if (emailService != null && correoUsuario != null && !correoUsuario.isBlank()) {
                try {
                    emailService.enviarComprobantePago(correoUsuario, comprobanteRechazado);
                } catch (Exception e) {
                    log.warn("No se pudo enviar el correo de fallo de conexión a {}: {}", correoUsuario, e.getMessage());
                }
            }

            throw new GestoPagoProveedorRechazoException("TIMEOUT", mensajeAmigable, comprobanteRechazado);
        } catch (GestoPagoProveedorRechazoException rechazoEx) {
            // Rechazo explícito del proveedor -> FALLIDA + reembolso (movimiento inverso)
            String mensajeAmigable = formatearMensajeRechazoAmigable(rechazoEx.getCodigoProveedor(), rechazoEx.getMessage());
            String numAutProveedor = rechazoEx.getNumAutorizacionProveedor();
            TransaccionPago transaccionFallida = (numAutProveedor != null && !numAutProveedor.isBlank())
                    ? pagoTransaccionHelper.reversarTransaccionFallida(
                            transaccionPendiente.getId(),
                            numeroCuenta,
                            rechazoEx.getCodigoProveedor(),
                            mensajeAmigable,
                            numAutProveedor
                    )
                    : pagoTransaccionHelper.reversarTransaccionFallida(
                            transaccionPendiente.getId(),
                            numeroCuenta,
                            rechazoEx.getCodigoProveedor(),
                            mensajeAmigable
                    );

            ComprobantePagoResponse comprobanteRechazado = transaccionPagoMapper.toComprobanteResponse(
                    transaccionFallida,
                    productoCatalogo,
                    numeroCuenta,
                    transaccionFallida.getCuenta().getSaldo(),
                    mensajeAmigable
            );
            comprobanteRechazado.setEstado(EstadoTransaccion.FALLIDA);
            comprobanteRechazado.setNumAutorizacion(numAutProveedor);
            if (rechazoEx.getCodigoProveedor() != null && rechazoEx.getCodigoProveedor().matches("-?\\d+")) {
                comprobanteRechazado.setCodigo(Integer.valueOf(rechazoEx.getCodigoProveedor()));
            } else {
                comprobanteRechazado.setCodigo(-1);
            }
            comprobanteRechazado.setMensaje(mensajeAmigable);

            if (emailService != null && correoUsuario != null && !correoUsuario.isBlank()) {
                try {
                    emailService.enviarComprobantePago(correoUsuario, comprobanteRechazado);
                } catch (Exception e) {
                    log.warn("No se pudo enviar el correo de rechazo a {}: {}", correoUsuario, e.getMessage());
                }
            }

            throw new GestoPagoProveedorRechazoException(rechazoEx.getCodigoProveedor(), mensajeAmigable, comprobanteRechazado);
        } catch (RuntimeException errorClaroEx) {
            // Cualquier otro error de comunicación / red / sistema antes de confirmar -> FALLIDA + reembolso inmediato
            String mensajeAmigable = "El servicio no está disponible temporalmente. Intenta nuevamente en unos minutos.";
            TransaccionPago transaccionFallida = pagoTransaccionHelper.reversarTransaccionFallida(
                    transaccionPendiente.getId(),
                    numeroCuenta,
                    "ERR",
                    mensajeAmigable
            );

            ComprobantePagoResponse comprobanteRechazado = transaccionPagoMapper.toComprobanteResponse(
                    transaccionFallida,
                    productoCatalogo,
                    numeroCuenta,
                    transaccionFallida.getCuenta().getSaldo(),
                    mensajeAmigable
            );
            comprobanteRechazado.setEstado(EstadoTransaccion.FALLIDA);
            comprobanteRechazado.setNumAutorizacion(null);
            comprobanteRechazado.setCodigo(-1);
            comprobanteRechazado.setMensaje(mensajeAmigable);

            if (emailService != null && correoUsuario != null && !correoUsuario.isBlank()) {
                try {
                    emailService.enviarComprobantePago(correoUsuario, comprobanteRechazado);
                } catch (Exception e) {
                    log.warn("No se pudo enviar el correo de error de pago a {}: {}", correoUsuario, e.getMessage());
                }
            }

            throw new GestoPagoProveedorRechazoException("ERR", mensajeAmigable, comprobanteRechazado);
        }

        // Segunda transacción corta (CODIGO == "01"): Confirmar EXITOSA y guardar comprobante
        TransaccionPago transaccionConfirmada = pagoTransaccionHelper.confirmarTransaccionExitosa(
                transaccionPendiente.getId(),
                xmlResponse
        );

        String mensajeExito = xmlResponse.obtenerTextoEfectivo() != null
                ? xmlResponse.obtenerTextoEfectivo()
                : "Pago aplicado exitosamente";

        ComprobantePagoResponse comprobanteExitoso = transaccionPagoMapper.toComprobanteResponse(
                transaccionConfirmada,
                productoCatalogo,
                numeroCuenta,
                transaccionPendiente.getCuenta().getSaldo(),
                mensajeExito
        );

        if (emailService != null && correoUsuario != null && !correoUsuario.isBlank()) {
            try {
                emailService.enviarComprobantePago(correoUsuario, comprobanteExitoso);
            } catch (Exception e) {
                log.warn("No se pudo enviar el correo de pago exitoso a {}: {}", correoUsuario, e.getMessage());
            }
        }

        return comprobanteExitoso;
    }

    private void validarUsuarioYClienteActivos(Integer usuarioId, Integer clienteId) {
        if (usuarioId == null || clienteId == null) {
            throw new AccesoDenegadoException("AUTH-003", "Se requiere una sesión de cliente válida para realizar pagos");
        }

        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new UsuarioNoEncontradoException(String.valueOf(usuarioId)));

        if (Boolean.FALSE.equals(usuario.getActivo())) {
            throw new UsuarioInactivoException(usuario.getCorreo());
        }

        if (usuario.getCliente() == null || !clienteId.equals(usuario.getCliente().getId())) {
            throw new AccesoDenegadoException("AUTH-004", "El usuario no corresponde al cliente de la sesión");
        }

        if (Boolean.FALSE.equals(usuario.getCliente().getActivo())) {
            throw new AccesoDenegadoException("CLIENTE-INACTIVO", ErrorCode.CLIENTE_INACTIVO.getMessage());
        }
    }

    private void validarCuentaActivaYPropiedad(String numeroCuenta, Integer clienteId) {
        Cuenta cuenta = cuentaRepository.findByNumeroCuenta(numeroCuenta)
                .orElseThrow(() -> new CuentaNoEncontradaException(numeroCuenta));

        if (cuenta.getCliente() == null || !clienteId.equals(cuenta.getCliente().getId())) {
            log.warn("AUTH-004: Intento de pago desde cuenta ajena {} por clienteId {}", numeroCuenta, clienteId);
            throw new AccesoDenegadoException("AUTH-004",
                    "Acceso denegado: No puede realizar pagos desde una cuenta que no le pertenece");
        }

        if (Boolean.FALSE.equals(cuenta.getActivo())) {
            throw new CuentaInactivaException(numeroCuenta);
        }
    }

    private void ejecutarValidacionPreviaReferenciaSiAplica(
            GestoPagoProducto productoCatalogo,
            CalculoOperacionPago calculo,
            String horaLocal) {

        if (!validarReferenciaPrevia) {
            return;
        }
        ModoCaptura modo = productoCatalogo.getModoCaptura();
        if (modo != ModoCaptura.PAGO_REFERENCIA && modo != ModoCaptura.PAGO_CODIGO_BARRAS) {
            return;
        }

        Optional<GestoPagoProducto> prodVerificacionOpt = catalogoConsultaService
                .buscarProductoVerificacionPorServicio(productoCatalogo.getIdServicio());

        if (prodVerificacionOpt.isEmpty()) {
            return;
        }

        GestoPagoProducto prodVerificacion = prodVerificacionOpt.get();
        GestoPagoSendTxPayload payloadVerificacion = GestoPagoSendTxPayload.builder()
                .idServicio(prodVerificacion.getIdServicio())
                .idProducto(prodVerificacion.getIdProducto())
                .tipoFront(4)
                .telefono(PagoReferenciaPayloadStrategy.TELEFONO_FIJO_SERVICIOS)
                .referencia(calculo.getReferenciaEnviada())
                .horaLocal(horaLocal)
                .montoPago(calculo.getMonto().toPlainString())
                .upc(generarUpcUnico())
                .unidad(unidadConfigurada)
                .build();

        try {
            gestoPagoIntegrationService.enviarTransaccion(payloadVerificacion);
            log.info("Validación previa de referencia (tipoFront 4) exitosa para idServicio={}",
                    productoCatalogo.getIdServicio());
        } catch (GestoPagoProveedorRechazoException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Validación previa de referencia no disponible ({}); continuando con el pago",
                    e.getClass().getSimpleName());
        }
    }

    private String obtenerUnidadNormalizada() {
        if (unidadConfigurada == null || unidadConfigurada.isBlank() || "1".equals(unidadConfigurada.trim())) {
            return "083";
        }
        String limpia = unidadConfigurada.trim();
        if (limpia.length() < 3) {
            return String.format("%3s", limpia).replace(' ', '0');
        }
        return limpia;
    }

    private String generarUpcUnico() {
        String candidato;
        int intentos = 0;
        do {
            StringBuilder sb = new StringBuilder(LONGITUD_UPC);
            for (int i = 0; i < LONGITUD_UPC; i++) {
                sb.append(CARACTERES_UPC.charAt(SECURE_RANDOM.nextInt(CARACTERES_UPC.length())));
            }
            candidato = sb.toString();
            intentos++;
        } while (intentos < 25 && transaccionPagoRepository.existsByUpc(candidato));
        return candidato;
    }

    /**
     * Convierte respuestas técnicas del proveedor (como JSONs internos, IPs o códigos crudos)
     * en mensajes claros, breves y comprensibles para el usuario final.
     */
    private String formatearMensajeRechazoAmigable(String codigoProveedor, String mensajeCrudo) {
        String codigo = codigoProveedor != null ? codigoProveedor.trim() : "";
        String crudo = mensajeCrudo != null ? mensajeCrudo.trim() : "";
        String lower = crudo.toLowerCase();

        // Casos donde el proveedor devuelve trazas técnicas, IPs o estructuras internas
        if ("55".equals(codigo) || lower.contains("validips") || lower.contains("validationcompleted")
                || lower.contains("isvalid=false") || lower.contains("codigodispositivo")) {
            return "El proveedor de servicios no se encuentra disponible temporalmente para autorizar este pago. Intenta nuevamente más tarde.";
        }
        if ("02".equals(codigo) || lower.contains("saldo insuficiente")) {
            return "El proveedor no pudo procesar el servicio en este momento. Intenta nuevamente más tarde.";
        }
        if ("56".equals(codigo) || lower.contains("monto inválido") || lower.contains("monto invalido")) {
            return "El monto ingresado no es aceptado por este servicio. Verifica el importe e intenta de nuevo.";
        }
        if ("50".equals(codigo) || lower.contains("referencia") || lower.contains("teléfono") || lower.contains("telefono")) {
            return "El servicio no aceptó el pago. Verifica que el número telefónico o referencia sean correctos.";
        }
        if ("82".equals(codigo) || "TIMEOUT".equalsIgnoreCase(codigo) || lower.contains("timeout") || lower.contains("tiempo de espera")) {
            return "No fue posible conectar con el proveedor en este momento. Intenta nuevamente más tarde.";
        }

        // Si es un texto técnico (llaves, stacktraces, HTTP o demasiado largo), usar mensaje limpio
        if (crudo.isEmpty() || crudo.contains("{") || crudo.contains("}") || crudo.contains("=")
                || crudo.contains("Exception") || crudo.length() > 140) {
            return "El servicio no pudo procesar el pago en este momento. Intenta nuevamente más tarde.";
        }

        // Limpiar prefijo técnico "Rechazado por GestoPago [código X]: ..." si viene envuelto
        String limpio = crudo.replaceFirst("^Rechazado por GestoPago\\s*\\[[^\\]]*\\]:\\s*", "")
                .replaceAll("\\s*\\(Tu saldo fue reembolsado automáticamente\\)\\s*$", "")
                .trim();

        return limpio.isEmpty()
                ? "El servicio no pudo procesar el pago en este momento. Intenta nuevamente más tarde."
                : limpio;
    }

    @Override
    public java.util.List<CompraHistorialResponse> consultarHistorialComprasExitosas(
            Integer clienteId,
            GenericRequest<HistorialComprasRequest> request) {
        if (clienteId == null) {
            throw new AccesoDenegadoException("No se identificó el cliente autenticado para consultar compras");
        }

        // Retornar todas las operaciones del cliente (exitosas, rechazadas y en revisión) ordenadas de la más reciente a la más antigua
        java.util.List<TransaccionPago> transacciones = transaccionPagoRepository
                .findByCuentaClienteIdOrderByFechaCreacionDesc(clienteId);

        return transacciones.stream()
                .map(this::toCompraHistorialResponse)
                .toList();
    }

    @Override
    public CompraHistorialResponse consultarDetalleCompra(
            Integer clienteId,
            GenericRequest<DetalleCompraRequest> request) {
        if (clienteId == null) {
            throw new AccesoDenegadoException("No se identificó el cliente autenticado");
        }
        if (request == null || request.getDatos() == null) {
            throw new ValidacionException("VALIDACION-001", "El cuerpo de la petición con 'datos' es requerido");
        }

        DetalleCompraRequest datos = request.getDatos();
        TransaccionPago tx;
        if (datos.getIdTransaccion() != null) {
            tx = transaccionPagoRepository.findByIdAndCuentaClienteId(datos.getIdTransaccion(), clienteId)
                    .orElseThrow(() -> new ValidacionException("PAGO-404", "No se encontró la compra especificada"));
        } else if (datos.getUpc() != null && !datos.getUpc().isBlank()) {
            tx = transaccionPagoRepository.findByUpcAndCuentaClienteId(datos.getUpc().trim(), clienteId)
                    .orElseThrow(() -> new ValidacionException("PAGO-404", "No se encontró la compra con el UPC especificado"));
        } else {
            throw new ValidacionException("VALIDACION-001", "Debe proporcionar idTransaccion o upc dentro de 'datos'");
        }

        return toCompraHistorialResponse(tx);
    }

    private CompraHistorialResponse toCompraHistorialResponse(TransaccionPago tx) {
        String nombreProd = "Producto #" + tx.getIdProducto();
        String nombreServ = "Servicio #" + tx.getIdServicio();
        String leyendaEfectiva = tx.getLeyenda();
        try {
            GestoPagoProducto prod = catalogoConsultaService.obtenerProductoSoportadoPorId(tx.getIdProducto());
            if (prod != null) {
                if (prod.getProducto() != null) nombreProd = prod.getProducto();
                if (prod.getServicio() != null) nombreServ = prod.getServicio();
                if ((leyendaEfectiva == null || leyendaEfectiva.isBlank())
                        && prod.getLegend() != null && !prod.getLegend().isBlank()) {
                    leyendaEfectiva = prod.getLegend();
                }
            }
        } catch (Exception ignored) {
        }

        CompraHistorialResponse response = CompraHistorialResponse.builder()
                .id(tx.getId())
                .fechaHora(tx.getFechaCreacion())
                .idProducto(tx.getIdProducto())
                .idServicio(tx.getIdServicio())
                .nombreProducto(nombreProd)
                .nombreServicio(nombreServ)
                .monto(tx.getMonto())
                .comision(tx.getComision())
                .totalCobrado(tx.getTotalCobrado())
                .upc(tx.getUpc())
                .referencia(tx.getReferenciaEnviada())
                .telefono(tx.getTelefonoEnviado())
                .numAutorizacion(tx.getNumAutorizacion())
                .folio(tx.getFolio())
                .pin(tx.getPinProducto())
                .leyenda(leyendaEfectiva)
                .estado(tx.getEstado() != null ? tx.getEstado().name() : null)
                .build();
        response.setMensaje(tx.getMensajeRespuesta());
        return response;
    }
}

