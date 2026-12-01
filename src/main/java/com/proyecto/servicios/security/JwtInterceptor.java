package com.proyecto.servicios.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.entity.usuario.Usuario;
import com.proyecto.servicios.model.ApiErrorResponse;
import com.proyecto.servicios.repositorys.usuario.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Optional;

@Component
@Slf4j
public class JwtInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper;
    private final UsuarioRepository usuarioRepository;

    public JwtInterceptor(JwtUtil jwtUtil, ObjectMapper objectMapper, UsuarioRepository usuarioRepository) {
        this.jwtUtil = jwtUtil;
        this.objectMapper = objectMapper;
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        // Permitir registro público de clientes (Onboarding)
        String uri = request.getRequestURI();
        if ("POST".equalsIgnoreCase(request.getMethod()) && (uri.endsWith("/clientes") || uri.endsWith("/clientes/") || uri.endsWith("/clientes/verificar-correo"))) {
            return true;
        }

        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            escribirError(response, HttpStatus.UNAUTHORIZED, "AUTH-003", "Token de autorización requerido en formato Bearer");
            return false;
        }

        String token = authHeader.substring(7).trim();
        if (!jwtUtil.validarToken(token)) {
            escribirError(response, HttpStatus.UNAUTHORIZED, "AUTH-006", "Token de autorización inválido o expirado");
            return false;
        }

        Integer usuarioId = jwtUtil.obtenerUsuarioId(token);
        String tokenSessionId = jwtUtil.obtenerSessionId(token);
        boolean esConsultaEstadoSesion = uri.endsWith("/auth/estado-sesion");

        if (usuarioId != null && !esConsultaEstadoSesion) {
            Optional<Usuario> usuarioOpt = usuarioRepository.findById(usuarioId);
            if (usuarioOpt.isPresent()) {
                Usuario usuario = usuarioOpt.get();
                if (Boolean.FALSE.equals(usuario.getActivo())) {
                    escribirError(response, HttpStatus.FORBIDDEN, "AUTH-002", "Usuario inactivo o bloqueado");
                    return false;
                }
                if (usuario.getSesionActivaId() == null) {
                    log.warn("AUTH-009: Sesión cerrada en servidor para usuario ID {}", usuarioId);
                    escribirError(response, HttpStatus.UNAUTHORIZED, "AUTH-009",
                            "Tu sesión ha sido finalizada. Por favor, inicia sesión nuevamente.");
                    return false;
                }
                if (tokenSessionId == null || !tokenSessionId.equals(usuario.getSesionActivaId())) {
                    log.warn("AUTH-009: Sesión invalidada para usuario ID {} debido a nuevo inicio de sesión en plataforma {}",
                            usuarioId, usuario.getPlataformaActiva());
                    escribirError(response, HttpStatus.UNAUTHORIZED, "AUTH-009",
                            "Tu sesión ha sido finalizada porque se inició sesión en otro dispositivo (" +
                                    (usuario.getPlataformaActiva() != null ? usuario.getPlataformaActiva() : "otra plataforma") + ").");
                    return false;
                }
            }
        }

        request.setAttribute("usuarioCorreo", jwtUtil.obtenerCorreo(token));
        request.setAttribute("usuarioId", usuarioId);
        request.setAttribute("clienteId", jwtUtil.obtenerClienteId(token));
        request.setAttribute("rol", jwtUtil.obtenerRol(token));
        request.setAttribute("sessionId", tokenSessionId);

        return true;
    }

    private void escribirError(HttpServletResponse response, HttpStatus status, String codigo, String mensaje) throws Exception {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ApiErrorResponse error = new ApiErrorResponse(codigo, mensaje);
        response.getWriter().write(objectMapper.writeValueAsString(error));
    }
}
