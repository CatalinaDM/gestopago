package com.proyecto.servicios.model.usuario;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ActualizarNipRequest {

    @NotBlank(message = "El NIP actual es obligatorio")
    @Pattern(regexp = "^\\d{4,6}$", message = "El NIP actual debe contener entre 4 y 6 dígitos numéricos")
    private String nipActual;

    @NotBlank(message = "El nuevo NIP de seguridad es obligatorio")
    @Pattern(regexp = "^\\d{4}$", message = "El nuevo NIP debe contener exactamente 4 dígitos numéricos")
    private String nipNuevo;

    @NotBlank(message = "La confirmación del nuevo NIP es obligatoria")
    @Pattern(regexp = "^\\d{4}$", message = "La confirmación del nuevo NIP debe contener exactamente 4 dígitos numéricos")
    private String confirmarNip;
}
