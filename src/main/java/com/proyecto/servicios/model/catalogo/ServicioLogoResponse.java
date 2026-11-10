package com.proyecto.servicios.model.catalogo;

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
public class ServicioLogoResponse extends GenericResponse {
    private Integer idServicio;
    private String formato;
    private String imagenBase64;
    private String dataUri;
}

