package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.GenericRequest;
import com.proyecto.servicios.model.GenericResponse;
import com.proyecto.servicios.model.usuario.ActualizarNipRequest;
import com.proyecto.servicios.model.usuario.ActualizarPasswordRequest;
import com.proyecto.servicios.model.usuario.ConfigurarNipRequest;
import com.proyecto.servicios.model.usuario.EstadoNipResponse;
import com.proyecto.servicios.model.usuario.UsuarioConsultaRequest;
import com.proyecto.servicios.model.usuario.UsuarioDesbloqueoRequest;
import com.proyecto.servicios.model.usuario.UsuarioResponse;
import com.proyecto.servicios.service.AutorizacionTransaccionService;
import com.proyecto.servicios.service.UsuarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/usuarios")
@Tag(name = "Usuarios", description = "Endpoints para administración de usuarios del sistema, gestión de NIP de seguridad, cambio de contraseña y desbloqueo de cuentas.")
public class UsuarioController {

    private final UsuarioService usuarioService;
    private final AutorizacionTransaccionService autorizacionTransaccionService;

    public UsuarioController(
            UsuarioService usuarioService,
            AutorizacionTransaccionService autorizacionTransaccionService) {
        this.usuarioService = usuarioService;
        this.autorizacionTransaccionService = autorizacionTransaccionService;
    }

    @GetMapping("/nip/estado")
    @Operation(
            summary = "Consultar estado del NIP de seguridad del usuario autenticado",
            description = "Indica si el usuario ya configuró su NIP personal de 4 dígitos para autorizar pagos, si está bloqueado y la fecha de última actualización."
    )
    public ResponseEntity<EstadoNipResponse> obtenerEstadoNip(
            @Parameter(hidden = true) @RequestAttribute(value = "usuarioId", required = false) Integer usuarioId) {
        return ResponseEntity.ok(autorizacionTransaccionService.obtenerEstadoNip(usuarioId));
    }

    @PostMapping("/nip/configurar")
    @Operation(
            summary = "Crear NIP de seguridad personal (primera vez)",
            description = "Permite al usuario autenticado definir su propio NIP transaccional de 4 dígitos si aún no cuenta con uno configurado."
    )
    public ResponseEntity<GenericResponse> configurarNip(
            @Valid @RequestBody GenericRequest<ConfigurarNipRequest> request,
            @Parameter(hidden = true) @RequestAttribute(value = "usuarioId", required = false) Integer usuarioId) {
        ConfigurarNipRequest datos = request != null ? request.getDatos() : null;
        return ResponseEntity.ok(autorizacionTransaccionService.configurarNip(usuarioId, datos));
    }

    @PutMapping("/nip/actualizar")
    @Operation(
            summary = "Modificar NIP de seguridad existente",
            description = "Permite al usuario autenticado cambiar su NIP transaccional validando su NIP actual y confirmando el nuevo NIP de 4 dígitos."
    )
    public ResponseEntity<GenericResponse> actualizarNip(
            @Valid @RequestBody GenericRequest<ActualizarNipRequest> request,
            @Parameter(hidden = true) @RequestAttribute(value = "usuarioId", required = false) Integer usuarioId) {
        ActualizarNipRequest datos = request != null ? request.getDatos() : null;
        return ResponseEntity.ok(autorizacionTransaccionService.actualizarNip(usuarioId, datos));
    }

    @PostMapping("/consulta")
    @Operation(
            summary = "Consultar usuario por ID (Solo Admin)",
            description = "Devuelve el perfil del usuario (correo, rol, estado activo, intentos fallidos) indicando su ID en el cuerpo de la petición. Requiere rol de Administrador."
    )
    public ResponseEntity<UsuarioResponse> obtenerPorId(
            @Valid @RequestBody GenericRequest<UsuarioConsultaRequest> request,
            @Parameter(hidden = true) @RequestAttribute(value = "rol", required = false) Integer rol) {
        if (rol == null || rol != 1) {
            throw new com.proyecto.servicios.exception.AccesoDenegadoException();
        }
        return ResponseEntity.ok(usuarioService.obtenerPorId(request));
    }

    @PutMapping("/actualizar-password")
    @Operation(
            summary = "Actualizar contraseña de usuario",
            description = "Permite cambiar la contraseña de acceso proporcionando la contraseña actual y la nueva contraseña. Valida que la nueva contraseña sea distinta de la actual y que cumpla los requisitos de seguridad. Solo el Administrador o el propio usuario dueño de la cuenta pueden ejecutar esta acción."
    )
    public ResponseEntity<GenericResponse> actualizarPassword(
            @Valid @RequestBody GenericRequest<ActualizarPasswordRequest> request,
            @Parameter(hidden = true) @RequestAttribute(value = "rol", required = false) Integer rol,
            @Parameter(hidden = true) @RequestAttribute(value = "usuarioId", required = false) Integer usuarioId) {

        Integer idTarget = request.getDatos() != null ? request.getDatos().getId() : null;
        if ((rol == null || rol != 1) && (usuarioId != null && !usuarioId.equals(idTarget))) {
            throw new com.proyecto.servicios.exception.AccesoDenegadoException();
        }

        GenericResponse response = usuarioService.actualizarPassword(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/desbloquear")
    @Operation(
            summary = "Desbloquear usuario suspendido (Solo Admin)",
            description = "Reactiva a un usuario que ha sido bloqueado tras alcanzar el número máximo de intentos fallidos de autenticación (3 intentos). Restablece los intentos a 0 y activa la cuenta. Requiere rol de Administrador."
    )
    public ResponseEntity<GenericResponse> desbloquearUsuario(
            @Valid @RequestBody GenericRequest<UsuarioDesbloqueoRequest> request,
            @Parameter(hidden = true) @RequestAttribute(value = "rol", required = false) Integer rol) {

        if (rol == null || rol != 1) {
            throw new com.proyecto.servicios.exception.AccesoDenegadoException();
        }

        return ResponseEntity.ok(usuarioService.desbloquearUsuario(request));
    }
}
