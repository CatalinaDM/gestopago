package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.usuario.Usuario;
import com.proyecto.servicios.exception.ContrasenaInvalidaException;
import com.proyecto.servicios.exception.UsuarioNoEncontradoException;
import com.proyecto.servicios.mapper.UsuarioMapper;
import com.proyecto.servicios.model.GenericRequest;
import com.proyecto.servicios.model.GenericResponse;
import com.proyecto.servicios.model.usuario.ActualizarPasswordRequest;
import com.proyecto.servicios.model.usuario.UsuarioConsultaRequest;
import com.proyecto.servicios.model.usuario.UsuarioDesbloqueoRequest;
import com.proyecto.servicios.model.usuario.UsuarioResponse;
import com.proyecto.servicios.repositorys.usuario.UsuarioRepository;
import com.proyecto.servicios.service.UsuarioService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class UsuarioServiceImpl implements UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final UsuarioMapper usuarioMapper;
    private final PasswordEncoder passwordEncoder;

    public UsuarioServiceImpl(
            UsuarioRepository usuarioRepository,
            UsuarioMapper usuarioMapper,
            PasswordEncoder passwordEncoder) {
        this.usuarioRepository = usuarioRepository;
        this.usuarioMapper = usuarioMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public UsuarioResponse obtenerPorId(GenericRequest<UsuarioConsultaRequest> request) {
        Integer id = request.getDatos() != null ? request.getDatos().getId() : null;
        return obtenerPorId(id);
    }

    @Override
    public UsuarioResponse obtenerPorId(Integer id) {
        log.info("Consultando usuario por ID: {}", id);
        if (id == null) {
            throw new UsuarioNoEncontradoException("ID nulo");
        }
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> {
                    log.warn("AUTH-001: Usuario no encontrado con ID: {}", id);
                    return new UsuarioNoEncontradoException(String.valueOf(id));
                });
        return usuarioMapper.toResponse(usuario);
    }

    @Override
    @Transactional
    public GenericResponse actualizarPassword(GenericRequest<ActualizarPasswordRequest> genericRequest) {
        ActualizarPasswordRequest datos = genericRequest.getDatos();
        Integer id = datos.getId();

        log.info("Actualizando contraseña para el usuario ID: {}", id);

        // Busca el usuario; lanza excepción si no existe
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> {
                    log.warn("AUTH-001: Usuario no encontrado con ID: {}", id);
                    return new UsuarioNoEncontradoException(String.valueOf(id));
                });

        // Verifica que la contraseña actual sea correcta
        if (!passwordEncoder.matches(datos.getPasswordActual(), usuario.getPassword())) {
            log.warn("AUTH-004: La contraseña actual es incorrecta para el usuario ID: {}", id);
            throw new ContrasenaInvalidaException("La contraseña actual no coincide");
        }

        // La nueva contraseña no puede ser igual a la actual
        if (passwordEncoder.matches(datos.getPasswordNuevo(), usuario.getPassword())) {
            log.warn("AUTH-005: La nueva contraseña es igual a la actual para el usuario ID: {}", id);
            throw new ContrasenaInvalidaException("La nueva contraseña no puede ser igual a la contraseña actual");
        }

        usuario.setPassword(passwordEncoder.encode(datos.getPasswordNuevo()));
        usuario.setIntentosFallidos(0);
        usuarioRepository.save(usuario);

        log.info("Contraseña actualizada exitosamente para el usuario ID: {}", id);

        GenericResponse response = new GenericResponse();
        response.setCodigo(0);
        response.setMensaje("Contraseña actualizada correctamente");
        return response;
    }

    @Override
    @Transactional
    public GenericResponse desbloquearUsuario(GenericRequest<UsuarioDesbloqueoRequest> request) {
        Integer id = request.getDatos() != null ? request.getDatos().getId() : null;
        return desbloquearUsuario(id);
    }

    @Override
    @Transactional
    public GenericResponse desbloquearUsuario(Integer id) {
        log.info("Desbloqueando usuario ID: {}", id);
        if (id == null) {
            throw new UsuarioNoEncontradoException("ID nulo");
        }
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> {
                    log.warn("AUTH-001: Usuario no encontrado con ID: {}", id);
                    return new UsuarioNoEncontradoException(String.valueOf(id));
                });

        usuario.setActivo(true);
        usuario.setIntentosFallidos(0);
        usuario.setIntentosFallidosNip(0);
        usuario.setNipBloqueadoHasta(null);
        usuarioRepository.save(usuario);
        log.info("Usuario ID: {} reactivado y desbloqueado exitosamente", id);
        return GenericResponse.success("Usuario desbloqueado y reactivado exitosamente");
    }
}
