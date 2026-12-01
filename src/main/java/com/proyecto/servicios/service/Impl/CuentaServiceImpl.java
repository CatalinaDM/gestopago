package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.cliente.Cuenta;
import com.proyecto.servicios.exception.CuentaInactivaException;
import com.proyecto.servicios.exception.CuentaNoEncontradaException;
import com.proyecto.servicios.exception.ValidacionException;
import com.proyecto.servicios.mapper.CuentaMapper;
import com.proyecto.servicios.model.cuenta.CuentaResponse;
import com.proyecto.servicios.model.cuenta.SaldoCuentaResponse;
import com.proyecto.servicios.repositorys.cliente.CuentaRepository;
import com.proyecto.servicios.service.CuentaService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
@Slf4j
public class CuentaServiceImpl implements CuentaService {

    private final CuentaRepository cuentaRepository;
    private final CuentaMapper cuentaMapper;

    public CuentaServiceImpl(CuentaRepository cuentaRepository, CuentaMapper cuentaMapper) {
        this.cuentaRepository = cuentaRepository;
        this.cuentaMapper = cuentaMapper;
    }

    @Override
    public CuentaResponse obtenerPorNumeroCuenta(String numeroCuenta) {
        log.info("Consultando cuenta por número: {}", numeroCuenta);
        Cuenta cuenta = buscarCuentaPorNumero(numeroCuenta);
        return cuentaMapper.toResponse(cuenta);
    }

    @Override
    public CuentaResponse obtenerPorNumeroCuenta(String numeroCuenta, Integer rol, Integer tokenClienteId) {
        log.info("Consultando cuenta por número: {} con validación de permisos (Rol: {}, ClienteId: {})",
                numeroCuenta, rol, tokenClienteId);
        Cuenta cuenta = buscarCuentaPorNumero(numeroCuenta);
        validarPropiedadCuenta(cuenta, rol, tokenClienteId);
        return cuentaMapper.toResponse(cuenta);
    }

    @Override
    public SaldoCuentaResponse obtenerSaldo(String numeroCuenta) {
        log.info("Consultando saldo de la cuenta: {}", numeroCuenta);
        Cuenta cuenta = buscarCuentaPorNumero(numeroCuenta);
        return cuentaMapper.toSaldoResponse(cuenta);
    }

    @Override
    public SaldoCuentaResponse obtenerSaldo(String numeroCuenta, Integer rol, Integer tokenClienteId) {
        log.info("Consultando saldo de la cuenta: {} con validación de permisos (Rol: {}, ClienteId: {})",
                numeroCuenta, rol, tokenClienteId);
        Cuenta cuenta = buscarCuentaPorNumero(numeroCuenta);
        validarPropiedadCuenta(cuenta, rol, tokenClienteId);
        return cuentaMapper.toSaldoResponse(cuenta);
    }

    @Override
    @Transactional
    public SaldoCuentaResponse depositar(String numeroCuenta, BigDecimal monto, Integer rol, Integer tokenClienteId) {
        if (numeroCuenta == null || numeroCuenta.isBlank()) {
            throw new ValidacionException("VALIDACION-001", "El número de cuenta destino es obligatorio");
        }
        if (monto == null || monto.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidacionException("VALIDACION-001", "El monto debe ser mayor a cero");
        }

        String cuentaDestinoNum = numeroCuenta.trim();
        BigDecimal montoNormalizado = monto.setScale(2, RoundingMode.HALF_UP);

        // Flujo 1: Administrador -> abona/deposita fondos directamente a cualquier cuenta activa
        if (rol != null && rol == 1) {
            log.info("ADMIN realizando depósito directo en cuenta: {} por ${}", cuentaDestinoNum, montoNormalizado);
            Cuenta cuentaDestino = cuentaRepository.findByNumeroCuentaForUpdate(cuentaDestinoNum)
                    .orElseThrow(() -> new CuentaNoEncontradaException(cuentaDestinoNum));

            if (Boolean.FALSE.equals(cuentaDestino.getActivo())) {
                throw new CuentaInactivaException(cuentaDestinoNum);
            }

            BigDecimal saldoActual = cuentaDestino.getSaldo() != null ? cuentaDestino.getSaldo() : BigDecimal.ZERO;
            BigDecimal nuevoSaldo = saldoActual.add(montoNormalizado).setScale(2, RoundingMode.HALF_UP);
            cuentaDestino.setSaldo(nuevoSaldo);
            cuentaRepository.save(cuentaDestino);

            log.info("Depósito administrativo aplicado exitosamente en cuenta: {}. Nuevo saldo: {}", cuentaDestinoNum, nuevoSaldo);
            SaldoCuentaResponse response = cuentaMapper.toSaldoResponse(cuentaDestino);
            response.setCodigo(0);
            response.setMensaje("Depósito aplicado exitosamente a la cuenta " + cuentaDestinoNum);
            return response;
        }

        // Flujo 2: Cliente -> transferencia entre cuentas (descuenta de su cuenta y abona a la cuenta destino)
        if (tokenClienteId == null) {
            throw new com.proyecto.servicios.exception.AccesoDenegadoException(
                    "AUTH-004", "No se pudo identificar tu cuenta de origen para realizar la transferencia.");
        }

        List<Cuenta> cuentasPropias = cuentaRepository.findByClienteId(tokenClienteId);
        if (cuentasPropias.isEmpty()) {
            throw new ValidacionException("CUENTA-001", "No cuentas con una cuenta bancaria asociada para realizar transferencias.");
        }

        boolean esCuentaPropia = cuentasPropias.stream()
                .anyMatch(c -> cuentaDestinoNum.equals(c.getNumeroCuenta()));
        if (esCuentaPropia) {
            throw new ValidacionException(
                    "CUENTA-004",
                    "No puedes depositar a tu propia cuenta. Para transferir fondos, ingresa el número de cuenta de otro usuario."
            );
        }

        String cuentaOrigenNum = cuentasPropias.stream()
                .filter(c -> Boolean.TRUE.equals(c.getActivo()))
                .map(Cuenta::getNumeroCuenta)
                .findFirst()
                .orElse(cuentasPropias.get(0).getNumeroCuenta());

        // Bloquear ambas cuentas en orden determinístico para prevenir deadlocks
        Cuenta cuentaOrigen;
        Cuenta cuentaDestino;
        if (cuentaOrigenNum.compareTo(cuentaDestinoNum) < 0) {
            cuentaOrigen = cuentaRepository.findByNumeroCuentaForUpdate(cuentaOrigenNum)
                    .orElseThrow(() -> new CuentaNoEncontradaException(cuentaOrigenNum));
            cuentaDestino = cuentaRepository.findByNumeroCuentaForUpdate(cuentaDestinoNum)
                    .orElseThrow(() -> new CuentaNoEncontradaException(cuentaDestinoNum));
        } else {
            cuentaDestino = cuentaRepository.findByNumeroCuentaForUpdate(cuentaDestinoNum)
                    .orElseThrow(() -> new CuentaNoEncontradaException(cuentaDestinoNum));
            cuentaOrigen = cuentaRepository.findByNumeroCuentaForUpdate(cuentaOrigenNum)
                    .orElseThrow(() -> new CuentaNoEncontradaException(cuentaOrigenNum));
        }

        if (Boolean.FALSE.equals(cuentaOrigen.getActivo())) {
            throw new CuentaInactivaException(cuentaOrigenNum);
        }
        if (Boolean.FALSE.equals(cuentaDestino.getActivo())) {
            throw new ValidacionException(
                    "CUENTA-002",
                    "La cuenta destino " + cuentaDestinoNum + " se encuentra inactiva o apagada y no puede recibir transferencias."
            );
        }

        BigDecimal saldoOrigen = cuentaOrigen.getSaldo() != null ? cuentaOrigen.getSaldo() : BigDecimal.ZERO;
        if (saldoOrigen.compareTo(montoNormalizado) < 0) {
            throw new ValidacionException(
                    "CUENTA-005",
                    "Saldo insuficiente para realizar la transferencia. Tu saldo disponible es $" + saldoOrigen.setScale(2, RoundingMode.HALF_UP) + " MXN."
            );
        }

        BigDecimal saldoDestino = cuentaDestino.getSaldo() != null ? cuentaDestino.getSaldo() : BigDecimal.ZERO;
        cuentaOrigen.setSaldo(saldoOrigen.subtract(montoNormalizado).setScale(2, RoundingMode.HALF_UP));
        cuentaDestino.setSaldo(saldoDestino.add(montoNormalizado).setScale(2, RoundingMode.HALF_UP));
        cuentaRepository.save(cuentaOrigen);
        cuentaRepository.save(cuentaDestino);

        log.info("Transferencia exitosa de {} -> {} por ${}. Nuevo saldo origen: {}",
                cuentaOrigenNum, cuentaDestinoNum, montoNormalizado, cuentaOrigen.getSaldo());

        SaldoCuentaResponse response = cuentaMapper.toSaldoResponse(cuentaOrigen);
        response.setCodigo(0);
        response.setMensaje("Transferencia de $" + montoNormalizado + " MXN enviada exitosamente a la cuenta " + cuentaDestinoNum);
        return response;
    }

    @Override
    @Transactional
    public CuentaResponse cambiarEstadoCuenta(String numeroCuenta, Boolean activo, Integer rol, Integer tokenClienteId) {
        if (numeroCuenta == null || numeroCuenta.isBlank()) {
            throw new ValidacionException("VALIDACION-001", "El número de cuenta es obligatorio");
        }
        if (activo == null) {
            throw new ValidacionException("VALIDACION-001", "El estado activo es obligatorio");
        }

        log.info("Cambiando estado de cuenta {} a activo={} (Rol: {}, ClienteId: {})", numeroCuenta, activo, rol, tokenClienteId);
        Cuenta cuenta = cuentaRepository.findByNumeroCuentaForUpdate(numeroCuenta.trim())
                .orElseThrow(() -> new CuentaNoEncontradaException(numeroCuenta));

        validarPropiedadCuenta(cuenta, rol, tokenClienteId);

        // Si un cliente (no admin) intenta encender su cuenta cuando su perfil fue dado de baja
        if (Boolean.TRUE.equals(activo) && (rol == null || rol != 1)
                && cuenta.getCliente() != null && Boolean.FALSE.equals(cuenta.getCliente().getActivo())) {
            throw new ValidacionException(
                    "CUENTA-003",
                    "Tu perfil se encuentra desactivado. Favor de ponerse en contacto con el administrador para reactivar tu cuenta."
            );
        }

        cuenta.setActivo(activo);
        cuentaRepository.save(cuenta);

        CuentaResponse response = cuentaMapper.toResponse(cuenta);
        response.setCodigo(0);
        response.setMensaje(Boolean.TRUE.equals(activo)
                ? "Tu tarjeta/cuenta ha sido encendida y está lista para operar."
                : "Tu tarjeta/cuenta ha sido apagada. No se permitirán pagos ni cargos hasta que la enciendas nuevamente.");
        return response;
    }

    @Override
    public List<CuentaResponse> obtenerCuentasActivas() {
        log.info("Consultando todas las cuentas activas");
        List<Cuenta> cuentas = cuentaRepository.findByActivoTrue();
        return cuentaMapper.toResponseList(cuentas);
    }

    @Override
    public List<CuentaResponse> obtenerCuentasPorCliente(Integer clienteId) {
        log.info("Consultando cuentas asociadas para el cliente ID: {}", clienteId);
        List<Cuenta> cuentas = cuentaRepository.findByClienteId(clienteId);
        return cuentaMapper.toResponseList(cuentas);
    }

    private Cuenta buscarCuentaPorNumero(String numeroCuenta) {
        return cuentaRepository.findByNumeroCuenta(numeroCuenta)
                .orElseThrow(() -> {
                    log.warn("CUENTA-001: Cuenta no encontrada con número: {}", numeroCuenta);
                    return new CuentaNoEncontradaException(numeroCuenta);
                });
    }

    private void validarPropiedadCuenta(Cuenta cuenta, Integer rol, Integer tokenClienteId) {
        // Si no es ADMIN (Rol 1), la cuenta debe pertenecer obligatoriamente al cliente del token
        if (rol == null || rol != 1) {
            if (tokenClienteId == null || cuenta.getCliente() == null || !tokenClienteId.equals(cuenta.getCliente().getId())) {
                log.warn("AUTH-004: Intento no autorizado de consultar cuenta {} perteneciente a cliente {}, desde token con clienteId {}",
                        cuenta.getNumeroCuenta(),
                        cuenta.getCliente() != null ? cuenta.getCliente().getId() : "null",
                        tokenClienteId);
                throw new com.proyecto.servicios.exception.AccesoDenegadoException(
                        "AUTH-004", "Acceso denegado: No tiene permisos para consultar una cuenta bancaria que no le pertenece");
            }
        }
    }
}
