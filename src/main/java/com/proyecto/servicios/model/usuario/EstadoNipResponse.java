package com.proyecto.servicios.model.usuario;

import com.proyecto.servicios.model.GenericResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
public class EstadoNipResponse extends GenericResponse {

    private Boolean nipConfigurado;
    private Boolean bloqueado;
    private LocalDateTime bloqueadoHasta;
    private LocalDateTime fechaActualizacionNip;
}
