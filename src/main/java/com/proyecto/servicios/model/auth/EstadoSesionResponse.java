package com.proyecto.servicios.model.auth;

import com.proyecto.servicios.model.GenericResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
public class EstadoSesionResponse extends GenericResponse {
    private Boolean sesionActiva;
    private String plataformaActiva;
    private Integer usuarioId;
    private String correo;
}

