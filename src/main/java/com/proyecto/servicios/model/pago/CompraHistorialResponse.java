package com.proyecto.servicios.model.pago;

import com.proyecto.servicios.model.GenericResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
public class CompraHistorialResponse extends GenericResponse {
    private Integer id;
    private LocalDateTime fechaHora;
    private Integer idProducto;
    private Integer idServicio;
    private String nombreProducto;
    private String nombreServicio;
    private BigDecimal monto;
    private BigDecimal comision;
    private BigDecimal totalCobrado;
    private String upc;
    private String referencia;
    private String telefono;
    private String numAutorizacion;
    private String folio;
    private String pin;
    private String leyenda;
    private String estado;
}

