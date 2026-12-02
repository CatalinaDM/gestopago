package com.proyecto.servicios.entity.usuario;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.proyecto.servicios.entity.cliente.Cliente;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "usuarios")
@Getter
@Setter
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id", unique = true)
    @JsonIgnore
    private Cliente cliente;

    @Column(name = "correo", nullable = false, unique = true, length = 100)
    private String correo;

    @JsonIgnore
    @Column(name = "password", nullable = false, length = 255)
    private String password;

    @Column(name = "rol", nullable = false)
    private Integer rol = 2;

    @Column(name = "intentos_fallidos", nullable = false)
    private Integer intentosFallidos = 0;

    @JsonIgnore
    @Column(name = "nip_hash", length = 255)
    private String nipHash;

    @Column(name = "intentos_fallidos_nip", nullable = false)
    private Integer intentosFallidosNip = 0;

    @Column(name = "nip_bloqueado_hasta")
    private LocalDateTime nipBloqueadoHasta;

    @Column(name = "fecha_actualizacion_nip")
    private LocalDateTime fechaActualizacionNip;

    @Column(name = "sesion_activa_id", length = 64)
    private String sesionActivaId;

    @Column(name = "plataforma_activa", length = 20)
    private String plataformaActiva;

    @Column(name = "fecha_sesion_activa")
    private LocalDateTime fechaSesionActiva;

    @JsonIgnore
    @Column(name = "otp_2fa_hash", length = 255)
    private String otp2faHash;

    @Column(name = "otp_2fa_expiracion")
    private LocalDateTime otp2faExpiracion;

    @Column(name = "otp_2fa_intentos", nullable = false)
    private Integer otp2faIntentos = 0;

    @Column(name = "activo", nullable = false)
    private Boolean activo = true;

    @Column(name = "fecha_creacion", nullable = false, updatable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "fecha_actualizacion", nullable = false)
    private LocalDateTime fechaActualizacion;

    @PrePersist
    void onCreate() {
        this.fechaCreacion = LocalDateTime.now();
        this.fechaActualizacion = LocalDateTime.now();
        if (this.rol == null) {
            this.rol = 2;
        }
        if (this.intentosFallidos == null) {
            this.intentosFallidos = 0;
        }
        if (this.intentosFallidosNip == null) {
            this.intentosFallidosNip = 0;
        }
        if (this.otp2faIntentos == null) {
            this.otp2faIntentos = 0;
        }
        if (this.activo == null) {
            this.activo = true;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.fechaActualizacion = LocalDateTime.now();
    }
}
