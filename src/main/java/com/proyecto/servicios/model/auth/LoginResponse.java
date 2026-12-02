package com.proyecto.servicios.model.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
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
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LoginResponse extends GenericResponse {

    private String token;
    @Builder.Default
    private String tokenType = "Bearer";
    private Integer usuarioId;
    private Integer clienteId;
    private String correo;
    private Integer rol;

    // Campos 2FA y Control Centralizado de Sesión Única
    private Boolean requiere2fa;
    private Boolean requiereConfirmacionCierre;
    private String plataformaActiva;
    private String demoOtp;
    private String mensaje;
}
