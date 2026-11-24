package com.proyecto.servicios.service.impl;

import com.proyecto.servicios.service.EmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@Slf4j
public class EmailServiceImpl implements EmailService {

    private final Optional<JavaMailSender> mailSender;

    @Autowired
    public EmailServiceImpl(Optional<JavaMailSender> mailSender) {
        this.mailSender = mailSender;
    }

    @Override
    public void enviarCodigo2fa(String correoDestino, String codigoOtp) {
        log.info("\n" +
                "================================================================================\n" +
                "📧 [GESTOPAGO - NOTIFICACIÓN DE SEGURIDAD 2FA]\n" +
                "Para: {}\n" +
                "Asunto: Tu código de seguridad GestoPago\n" +
                "--------------------------------------------------------------------------------\n" +
                "Hola,\n\n" +
                "Tu código de verificación de 6 dígitos para acceder a GestoPago es: {}\n\n" +
                "Este código es de uso único y tiene una validez de 1 minuto y medio.\n" +
                "Si no solicitaste este código, por favor ignora este mensaje.\n" +
                "================================================================================",
                correoDestino, codigoOtp);

        mailSender.ifPresent(sender -> {
            try {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setTo(correoDestino);
                message.setSubject("Tu código de verificación GestoPago");
                message.setText("Tu código de verificación de 6 dígitos es: " + codigoOtp + "\n\nVálido durante 1 minuto y medio.");
                sender.send(message);
                log.info("Correo electrónico enviado con éxito a {}", correoDestino);
            } catch (Exception e) {
                log.warn("No se pudo enviar el correo vía SMTP a {}: {}", correoDestino, e.getMessage());
            }
        });
    }
}

