package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.auth.EstadoSesionResponse;
import com.proyecto.servicios.model.auth.LoginRequest;
import com.proyecto.servicios.model.auth.LoginResponse;
import com.proyecto.servicios.model.auth.Verificar2faRequest;
import com.proyecto.servicios.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/auth")
@Tag(name = "Autenticación", description = "Endpoints de autenticación, 2FA y control centralizado de sesión única.")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    @Operation(
            summary = "Paso 1: Validar credenciales, detectar sesión activa y generar 2FA",
            description = "Valida correo y contraseña. Si existe una sesión activa en otra plataforma (Web/Móvil), devuelve aviso de confirmación. Si no, genera el código OTP de 6 dígitos de segundo factor (2FA)."
    )
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/verificar-2fa")
    @Operation(
            summary = "Paso 2: Validar código 2FA y emitir Token JWT con sesión única",
            description = "Valida el código OTP de 6 dígitos generado en el servidor. Si es correcto, registra la nueva sesión activa (invalidando sesiones previas) y emite el token JWT."
    )
    public ResponseEntity<LoginResponse> verificar2fa(@Valid @RequestBody Verificar2faRequest request) {
        return ResponseEntity.ok(authService.verificar2fa(request));
    }

    @PostMapping("/reenviar-2fa")
    @Operation(
            summary = "Reenviar código 2FA al correo",
            description = "Genera un nuevo código OTP de 6 dígitos con validez de 5 minutos y lo envía al correo del usuario."
    )
    public ResponseEntity<LoginResponse> reenviar2fa(@RequestBody Map<String, String> request) {
        String correo = request != null ? request.get("correo") : null;
        String plataforma = request != null ? request.get("plataforma") : null;
        if (correo == null || correo.isBlank()) {
            throw new com.proyecto.servicios.exception.ValidacionException("2FA-002", "El correo es obligatorio para reenviar el código");
        }
        return ResponseEntity.ok(authService.reenviar2fa(correo.trim(), plataforma));
    }

    @PostMapping("/logout")
    @Operation(
            summary = "Cerrar sesión activa",
            description = "Invalida en el servidor la sesión activa del usuario autenticado, impidiendo futuros accesos con el token previo."
    )
    public ResponseEntity<Map<String, Object>> logout(
            @Parameter(hidden = true) @RequestAttribute(value = "usuarioId", required = false) Integer usuarioId) {
        authService.cerrarSesion(usuarioId);
        return ResponseEntity.ok(Map.of(
                "exito", true,
                "mensaje", "Sesión cerrada correctamente"
        ));
    }

    @PostMapping("/estado-sesion")
    @Operation(
            summary = "Verificar estado de sesión única",
            description = "Permite a las aplicaciones Web y Móvil comprobar si la sesión actual sigue siendo la activa en el servidor o fue cerrada desde otro dispositivo."
    )
    public ResponseEntity<EstadoSesionResponse> estadoSesion(
            @Parameter(hidden = true) @RequestAttribute(value = "usuarioId", required = false) Integer usuarioId,
            @Parameter(hidden = true) @RequestAttribute(value = "sessionId", required = false) String sessionId) {
        return ResponseEntity.ok(authService.obtenerEstadoSesion(usuarioId, sessionId));
    }
}
