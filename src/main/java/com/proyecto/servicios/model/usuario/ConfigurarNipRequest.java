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
public class ConfigurarNipRequest {

    @NotBlank(message = "El NIP de seguridad es obligatorio")
    @Pattern(regexp = "^\\d{4}$", message = "El NIP de seguridad debe contener exactamente 4 dígitos numéricos")
    private String nipNuevo;

    @NotBlank(message = "La confirmación del NIP es obligatoria")
    @Pattern(regexp = "^\\d{4}$", message = "La confirmación del NIP debe contener exactamente 4 dígitos numéricos")
    private String confirmarNip;
}
