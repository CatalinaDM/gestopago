package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.usuario.Usuario;
import com.proyecto.servicios.exception.CredencialesInvalidasException;
import com.proyecto.servicios.exception.UsuarioInactivoException;
import com.proyecto.servicios.exception.UsuarioNoEncontradoException;
import com.proyecto.servicios.exception.ValidacionException;
import com.proyecto.servicios.model.auth.EstadoSesionResponse;
import com.proyecto.servicios.model.auth.LoginRequest;
import com.proyecto.servicios.model.auth.LoginResponse;
import com.proyecto.servicios.model.auth.Verificar2faRequest;
import com.proyecto.servicios.repositorys.usuario.UsuarioRepository;
import com.proyecto.servicios.security.JwtUtil;
import com.proyecto.servicios.service.AuthService;
import com.proyecto.servicios.service.AutorizacionTransaccionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@Slf4j
public class AuthServiceImpl implements AuthService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AutorizacionTransaccionService autorizacionTransaccionService;
    private final com.proyecto.servicios.service.EmailService emailService;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthServiceImpl(
            UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            JwtUtil jwtUtil) {
        this(usuarioRepository, passwordEncoder, jwtUtil, null, null);
    }

    @Autowired
    public AuthServiceImpl(
            UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            JwtUtil jwtUtil,
            AutorizacionTransaccionService autorizacionTransaccionService,
            com.proyecto.servicios.service.EmailService emailService) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.autorizacionTransaccionService = autorizacionTransaccionService;
        this.emailService = emailService;
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        log.info("Iniciando autenticación para el usuario: {}", request.getCorreo());

        Usuario usuario = usuarioRepository.findByCorreo(request.getCorreo())
                .orElseThrow(() -> {
                    log.warn("AUTH-001: Usuario no encontrado con correo: {}", request.getCorreo());
                    return new UsuarioNoEncontradoException(request.getCorreo());
                });

        if (usuario.getCliente() != null && Boolean.FALSE.equals(usuario.getCliente().getActivo())) {
            log.warn("AUTH-002: Intento de inicio de sesión de cliente dado de baja: {}", request.getCorreo());
            throw new UsuarioInactivoException("AUTH-002", "Tu cuenta se encuentra desactivada. Favor de ponerse en contacto con el administrador para solicitar su reactivación.");
        }

        if (Boolean.FALSE.equals(usuario.getActivo())) {
            log.warn("AUTH-002: Intento de inicio de sesión de usuario inactivo o bloqueado: {}", request.getCorreo());
            if (usuario.getIntentosFallidos() != null && usuario.getIntentosFallidos() >= 3) {
                throw new UsuarioInactivoException("AUTH-002", "Tu cuenta ha sido bloqueada por exceder el límite de 3 intentos fallidos de acceso. Favor de ponerse en contacto con el administrador para desbloquearla.");
            }
            throw new UsuarioInactivoException("AUTH-002", "Tu cuenta se encuentra desactivada o suspendida. Favor de ponerse en contacto con el administrador.");
        }

        if (!passwordEncoder.matches(request.getPassword(), usuario.getPassword())) {
            int intentos = (usuario.getIntentosFallidos() != null ? usuario.getIntentosFallidos() : 0) + 1;
            usuario.setIntentosFallidos(intentos);
            if (intentos >= 3) {
                usuario.setActivo(false);
                usuarioRepository.save(usuario);
                log.warn("AUTH-002: Usuario bloqueado por alcanzar 3 intentos fallidos de login: {}", request.getCorreo());
                throw new UsuarioInactivoException("AUTH-002", "Cuenta bloqueada: has excedido el límite de 3 intentos fallidos de contraseña. Favor de ponerse en contacto con el administrador para desbloquear tu cuenta.");
            }
            usuarioRepository.save(usuario);
            int restantes = 3 - intentos;
            log.warn("AUTH-003: Contraseña incorrecta para el usuario: {} (Intento {}/3)", request.getCorreo(), intentos);
            throw new CredencialesInvalidasException(
                    "Contraseña incorrecta. Te " + (restantes == 1 ? "queda 1 intento" : "quedan " + restantes + " intentos") + " antes de que tu cuenta sea bloqueada.");
        }

        // Resetear contador de intentos tras contraseña correcta
        if (usuario.getIntentosFallidos() != null && usuario.getIntentosFallidos() > 0) {
            usuario.setIntentosFallidos(0);
            usuarioRepository.save(usuario);
        }

        // El NIP transaccional es definido por el propio usuario (no se autogenera al iniciar sesión)

        String plataforma = request.getPlataforma() != null ? request.getPlataforma().toUpperCase() : null;

        if (plataforma != null && !plataforma.isBlank()) {
            if (tieneSesionVigente(usuario)
                    && !Boolean.TRUE.equals(request.getForzarCierreSesion())) {
                String plataformaActual = usuario.getPlataformaActiva() != null && !usuario.getPlataformaActiva().isBlank()
                        ? usuario.getPlataformaActiva()
                        : "OTRO DISPOSITIVO";
                log.info("Detectada sesión activa existente en {} para usuario: {}", plataformaActual, usuario.getCorreo());
                return LoginResponse.builder()
                        .requiereConfirmacionCierre(true)
                        .plataformaActiva(plataformaActual)
                        .correo(usuario.getCorreo())
                        .mensaje("Existe una sesión activa en la plataforma " + plataformaActual +
                                ". ¿Deseas finalizar la sesión anterior para ingresar aquí?")
                        .build();
            }

            // Generar código OTP de 6 dígitos para 2FA
            String otp = String.format("%06d", secureRandom.nextInt(1000000));
            usuario.setOtp2faHash(passwordEncoder.encode(otp));
            usuario.setOtp2faExpiracion(LocalDateTime.now().plusSeconds(90));
            usuario.setOtp2faIntentos(0);
            usuarioRepository.save(usuario);

            // Enviar código OTP por correo electrónico
            if (emailService != null) {
                emailService.enviarCodigo2fa(usuario.getCorreo(), otp);
            }

            log.info("Código OTP 2FA generado y enviado exitosamente para {} (Válido 1 minuto y medio)", usuario.getCorreo());

            return LoginResponse.builder()
                    .requiere2fa(true)
                    .correo(usuario.getCorreo())
                    .plataformaActiva(usuario.getPlataformaActiva())
                    .demoOtp(null)
                    .mensaje("Código de verificación 2FA enviado a tu correo registrado. Ingrésalo para completar el acceso.")
                    .build();
        }

        // Modo legacy / compatibilidad directa (sin 2FA cuando plataforma es null)
        Integer clienteId = usuario.getCliente() != null ? usuario.getCliente().getId() : null;
        Integer rol = usuario.getRol() != null ? usuario.getRol() : 2;
        String nuevaSesionId = UUID.randomUUID().toString();
        usuario.setSesionActivaId(nuevaSesionId);
        usuario.setPlataformaActiva("WEB");
        usuario.setFechaSesionActiva(LocalDateTime.now());
        usuarioRepository.save(usuario);

        String token = jwtUtil.generarToken(usuario.getCorreo(), usuario.getId(), clienteId, rol, nuevaSesionId);
        log.info("Autenticación exitosa directa para usuario ID: {} (Rol: {})", usuario.getId(), rol == 1 ? "ADMIN" : "CLIENTE");

        return LoginResponse.builder()
                .token(token)
                .tokenType("Bearer")
                .usuarioId(usuario.getId())
                .clienteId(clienteId)
                .correo(usuario.getCorreo())
                .rol(rol)
                .requiere2fa(false)
                .build();
    }

    @Override
    public LoginResponse verificar2fa(Verificar2faRequest request) {
        log.info("Iniciando verificación de 2FA para: {}", request.getCorreo());

        Usuario usuario = usuarioRepository.findByCorreo(request.getCorreo())
                .orElseThrow(() -> new UsuarioNoEncontradoException(request.getCorreo()));

        if (usuario.getCliente() != null && Boolean.FALSE.equals(usuario.getCliente().getActivo())) {
            throw new UsuarioInactivoException("AUTH-002", "Tu cuenta se encuentra desactivada. Favor de ponerse en contacto con el administrador.");
        }

        if (Boolean.FALSE.equals(usuario.getActivo())) {
            throw new UsuarioInactivoException(request.getCorreo());
        }

        if (usuario.getOtp2faHash() == null || usuario.getOtp2faExpiracion() == null) {
            throw new ValidacionException("2FA-001", "No hay un código 2FA pendiente o ya fue utilizado. Por favor, inicie sesión nuevamente.");
        }

        if (LocalDateTime.now().isAfter(usuario.getOtp2faExpiracion())) {
            usuario.setOtp2faHash(null);
            usuario.setOtp2faExpiracion(null);
            usuarioRepository.save(usuario);
            throw new ValidacionException("2FA-002", "El código 2FA ha expirado. Por favor, inicie sesión nuevamente para generar uno nuevo.");
        }

        if (!passwordEncoder.matches(request.getCodigoOtp(), usuario.getOtp2faHash())) {
            int intentos = (usuario.getOtp2faIntentos() != null ? usuario.getOtp2faIntentos() : 0) + 1;
            usuario.setOtp2faIntentos(intentos);
            if (intentos >= 3) {
                usuario.setOtp2faHash(null);
                usuario.setOtp2faExpiracion(null);
                usuarioRepository.save(usuario);
                throw new ValidacionException("2FA-003", "Ha superado el límite de 3 intentos para el código 2FA. Por favor, inicie sesión nuevamente.");
            }
            usuarioRepository.save(usuario);
            throw new ValidacionException("2FA-004", "Código 2FA incorrecto. Intento " + intentos + " de 3.");
        }

        // OTP validado correctamente: limpiar datos 2FA
        usuario.setOtp2faHash(null);
        usuario.setOtp2faExpiracion(null);
        usuario.setOtp2faIntentos(0);

        // Registrar nueva sesión única invalidando cualquier sesión anterior
        String nuevaSesionId = UUID.randomUUID().toString();
        usuario.setSesionActivaId(nuevaSesionId);
        usuario.setPlataformaActiva(request.getPlataforma() != null ? request.getPlataforma().toUpperCase() : "WEB");
        usuario.setFechaSesionActiva(LocalDateTime.now());
        usuarioRepository.save(usuario);

        Integer clienteId = usuario.getCliente() != null ? usuario.getCliente().getId() : null;
        Integer rol = usuario.getRol() != null ? usuario.getRol() : 2;
        String token = jwtUtil.generarToken(usuario.getCorreo(), usuario.getId(), clienteId, rol, nuevaSesionId);

        log.info("2FA exitoso para usuario ID {} en plataforma {}. Nueva sesión: {}",
                usuario.getId(), usuario.getPlataformaActiva(), nuevaSesionId);

        return LoginResponse.builder()
                .token(token)
                .tokenType("Bearer")
                .usuarioId(usuario.getId())
                .clienteId(clienteId)
                .correo(usuario.getCorreo())
                .rol(rol)
                .requiere2fa(false)
                .plataformaActiva(usuario.getPlataformaActiva())
                .mensaje("Autenticación y 2FA completados exitosamente")
                .build();
    }

    @Override
    public LoginResponse reenviar2fa(String correo, String plataforma) {
        log.info("Reenviando código 2FA para usuario: {}", correo);

        Usuario usuario = usuarioRepository.findByCorreo(correo)
                .orElseThrow(() -> new UsuarioNoEncontradoException(correo));

        if (Boolean.FALSE.equals(usuario.getActivo())) {
            throw new UsuarioInactivoException(correo);
        }

        String otp = String.format("%06d", secureRandom.nextInt(1000000));
        usuario.setOtp2faHash(passwordEncoder.encode(otp));
        usuario.setOtp2faExpiracion(LocalDateTime.now().plusSeconds(90));
        usuario.setOtp2faIntentos(0);
        usuarioRepository.save(usuario);

        if (emailService != null) {
            emailService.enviarCodigo2fa(usuario.getCorreo(), otp);
        }

        log.info("Nuevo código OTP 2FA reenviado exitosamente para {} (Válido 1 minuto y medio)", usuario.getCorreo());

        return LoginResponse.builder()
                .requiere2fa(true)
                .correo(usuario.getCorreo())
                .plataformaActiva(plataforma != null ? plataforma.toUpperCase() : usuario.getPlataformaActiva())
                .demoOtp(null)
                .mensaje("Nuevo código de verificación 2FA enviado a tu correo. Validez: 1 minuto y medio.")
                .build();
    }

    @Override
    public void cerrarSesion(Integer usuarioId) {
        if (usuarioId != null) {
            usuarioRepository.findById(usuarioId).ifPresent(u -> {
                u.setSesionActivaId(null);
                u.setPlataformaActiva(null);
                u.setFechaSesionActiva(null);
                usuarioRepository.save(u);
                log.info("Sesión cerrada en servidor para usuario ID: {}", usuarioId);
            });
        }
    }

    private boolean tieneSesionVigente(Usuario usuario) {
        if (usuario.getSesionActivaId() == null) {
            return false;
        }
        if (usuario.getFechaSesionActiva() != null) {
            long ttlMs = jwtUtil.getExpirationMs() > 0 ? jwtUtil.getExpirationMs() : 86400000L;
            LocalDateTime expiracion = usuario.getFechaSesionActiva().plus(Duration.ofMillis(ttlMs));
            if (LocalDateTime.now().isAfter(expiracion)) {
                usuario.setSesionActivaId(null);
                usuario.setPlataformaActiva(null);
                usuario.setFechaSesionActiva(null);
                usuarioRepository.save(usuario);
                return false;
            }
        }
        return true;
    }

    @Override
    public EstadoSesionResponse obtenerEstadoSesion(Integer usuarioId, String sessionId) {
        if (usuarioId == null) {
            return EstadoSesionResponse.builder().sesionActiva(false).build();
        }
        return usuarioRepository.findById(usuarioId)
                .map(u -> {
                    boolean activa = u.getSesionActivaId() != null && u.getSesionActivaId().equals(sessionId);
                    return EstadoSesionResponse.builder()
                            .sesionActiva(activa)
                            .plataformaActiva(u.getPlataformaActiva())
                            .usuarioId(u.getId())
                            .correo(u.getCorreo())
                            .build();
                })
                .orElse(EstadoSesionResponse.builder().sesionActiva(false).build());
    }
}
