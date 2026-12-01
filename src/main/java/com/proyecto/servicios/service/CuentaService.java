package com.proyecto.servicios.service;

import com.proyecto.servicios.model.cuenta.CuentaResponse;
import com.proyecto.servicios.model.cuenta.SaldoCuentaResponse;

import java.math.BigDecimal;
import java.util.List;

public interface CuentaService {

    CuentaResponse obtenerPorNumeroCuenta(String numeroCuenta);

    CuentaResponse obtenerPorNumeroCuenta(String numeroCuenta, Integer rol, Integer tokenClienteId);

    SaldoCuentaResponse obtenerSaldo(String numeroCuenta);

    SaldoCuentaResponse obtenerSaldo(String numeroCuenta, Integer rol, Integer tokenClienteId);

    SaldoCuentaResponse depositar(String numeroCuenta, BigDecimal monto, Integer rol, Integer tokenClienteId);

    CuentaResponse cambiarEstadoCuenta(String numeroCuenta, Boolean activo, Integer rol, Integer tokenClienteId);

    List<CuentaResponse> obtenerCuentasActivas();

    List<CuentaResponse> obtenerCuentasPorCliente(Integer clienteId);
}
