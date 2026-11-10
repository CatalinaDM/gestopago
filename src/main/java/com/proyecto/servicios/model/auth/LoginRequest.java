package com.proyecto.servicios.model.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginRequest {

    @NotBlank(message = "El correo electrónico es obligatorio")
    @Email(message = "El correo electrónico debe tener un formato válido")
    private String correo;

    @NotBlank(message = "La contraseña es obligatoria")
    private String password;

    public LoginRequest(String correo, String password) {
        this.correo = correo;
        this.password = password;
        this.plataforma = null;
        this.forzarCierreSesion = false;
    }

    /**
     * Plataforma desde la que se origina el acceso: "WEB" o "MOVIL".
     */
    @Builder.Default
    private String plataforma = "WEB";

    /**
     * Si es true, finaliza la sesión activa previa en la otra plataforma y permite el acceso.
     */
    @Builder.Default
    private Boolean forzarCierreSesion = false;
}
