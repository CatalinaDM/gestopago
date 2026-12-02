-- Migración V8: Campos para control centralizado de sesión única (Web vs Móvil) y autenticación 2FA (OTP)

ALTER TABLE usuarios
    ADD COLUMN IF NOT EXISTS sesion_activa_id VARCHAR(64),
    ADD COLUMN IF NOT EXISTS plataforma_activa VARCHAR(20),
    ADD COLUMN IF NOT EXISTS fecha_sesion_activa TIMESTAMP,
    ADD COLUMN IF NOT EXISTS otp_2fa_hash VARCHAR(255),
    ADD COLUMN IF NOT EXISTS otp_2fa_expiracion TIMESTAMP,
    ADD COLUMN IF NOT EXISTS otp_2fa_intentos INTEGER NOT NULL DEFAULT 0;

