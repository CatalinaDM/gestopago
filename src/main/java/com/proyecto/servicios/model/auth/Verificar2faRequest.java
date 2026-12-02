package com.proyecto.servicios.model.auth;

import jakarta.validation.constraints.Email;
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
public class Verificar2faRequest {

    @NotBlank(message = "El correo electrónico es obligatorio")
    @Email(message = "El correo electrónico debe tener un formato válido")
    private String correo;

    @NotBlank(message = "El código OTP de 6 dígitos es obligatorio")
    @Pattern(regexp = "^[0-9]{6}$", message = "El código OTP debe contener exactamente 6 dígitos numéricos")
    private String codigoOtp;

    @Builder.Default
    private String plataforma = "WEB";

    @Builder.Default
    private Boolean forzarCierreSesion = true;
}

