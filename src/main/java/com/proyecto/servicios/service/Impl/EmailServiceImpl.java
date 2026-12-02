package com.proyecto.servicios.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.enums.EstadoTransaccion;
import com.proyecto.servicios.model.pago.ComprobantePagoResponse;
import com.proyecto.servicios.service.EmailService;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Slf4j
public class EmailServiceImpl implements EmailService {

    private static final String BREVO_API_URL = "https://api.brevo.com/v3/smtp/email";

    private final Optional<JavaMailSender> mailSender;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${brevo.api-key:}")
    private String brevoApiKey;

    @Value("${brevo.sender-email:}")
    private String brevoSenderEmail;

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final DecimalFormat FORMATO_MONEDA = new DecimalFormat("#,##0.00");

    @Autowired
    public EmailServiceImpl(Optional<JavaMailSender> mailSender) {
        this.mailSender = mailSender;
    }

    @Override
    public void enviarCodigo2fa(String correoDestino, String codigoOtp) {
        String codigoLimpio = codigoOtp != null ? codigoOtp.trim() : "";

        log.info("\n" +
                "================================================================================\n" +
                "[GESTOPAGO - CODIGO DE VERIFICACION 2FA]\n" +
                "Para: {}\n" +
                "Asunto: GestoPago - Tu código de verificación: {}\n" +
                "--------------------------------------------------------------------------------\n" +
                "Tu código de verificación de 6 dígitos para acceder a GestoPago es: {}\n" +
                "Este código es de un solo uso y tiene una vigencia de 90 segundos.\n" +
                "================================================================================",
                correoDestino, codigoLimpio, codigoLimpio);

        String asunto = "GestoPago - Código de verificación: " + codigoLimpio;
        enviarCorreoHtml(correoDestino, asunto, construirHtml2fa(codigoLimpio), "2FA");
    }

    @Override
    public void enviarComprobantePago(String correoDestino, ComprobantePagoResponse comprobante) {
        boolean esRechazado = comprobante.getEstado() == EstadoTransaccion.FALLIDA ||
                (comprobante.getCodigo() != null && comprobante.getCodigo() != 0);

        String servicioNombre = comprobante.getServicio() != null && !comprobante.getServicio().isBlank()
                ? comprobante.getServicio()
                : "Servicio";

        String estadoTexto = esRechazado ? "Operación Rechazada" : "Pago Confirmado";
        String asunto = "GestoPago - " + estadoTexto + " · " + servicioNombre;

        log.info("\n" +
                "================================================================================\n" +
                "[GESTOPAGO - COMPROBANTE DE OPERACION]\n" +
                "Para: {}\n" +
                "Asunto: {}\n" +
                "Servicio: {} | Producto: {}\n" +
                "Monto: ${} | Estatus: {}\n" +
                "UPC: {} | Folio Op: #{}\n" +
                "--------------------------------------------------------------------------------",
                correoDestino, asunto, servicioNombre, comprobante.getProducto(),
                comprobante.getTotalCobrado() != null ? comprobante.getTotalCobrado() : comprobante.getMonto(),
                estadoTexto, comprobante.getUpc(), comprobante.getIdTransaccion());

        enviarCorreoHtml(correoDestino, asunto, construirHtmlComprobante(comprobante, esRechazado), "comprobante");
    }

    private void enviarCorreoHtml(String correoDestino, String asunto, String html, String tipo) {
        String remitente = (brevoSenderEmail != null && !brevoSenderEmail.isBlank())
                ? brevoSenderEmail.trim()
                : (mailUsername != null ? mailUsername.trim() : "");

        if (brevoApiKey != null && !brevoApiKey.isBlank()) {
            if (remitente.isEmpty()) {
                log.warn("BREVO_API_KEY configurada pero falta MAIL_USERNAME o BREVO_SENDER_EMAIL.");
                return;
            }
            enviarPorBrevoHttps(remitente, correoDestino, asunto, html, tipo);
            return;
        }

        mailSender.ifPresent(sender -> {
            if (remitente.isEmpty()) {
                log.info("No hay credenciales MAIL_USERNAME configuradas. El correo {} se mantiene en consola.", tipo);
                return;
            }
            try {
                MimeMessage mimeMessage = sender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
                helper.setFrom(remitente, "GestoPago");
                helper.setTo(correoDestino);
                helper.setSubject(asunto);
                helper.setText(html, true);

                sender.send(mimeMessage);
                log.info("Correo {} enviado con éxito vía SMTP a {}", tipo, correoDestino);
            } catch (Exception e) {
                log.warn("No se pudo enviar el correo {} vía SMTP a {}: {}", tipo, correoDestino, e.getMessage());
            }
        });
    }

    private void enviarPorBrevoHttps(String remitente, String correoDestino, String asunto, String html, String tipo) {
        try {
            Map<String, Object> payload = Map.of(
                    "sender", Map.of("name", "GestoPago", "email", remitente),
                    "to", List.of(Map.of("email", correoDestino)),
                    "subject", asunto,
                    "htmlContent", html
            );
            String jsonBody = objectMapper.writeValueAsString(payload);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BREVO_API_URL))
                    .timeout(Duration.ofSeconds(15))
                    .header("accept", "application/json")
                    .header("content-type", "application/json")
                    .header("api-key", brevoApiKey.trim())
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("Correo {} enviado con éxito vía Brevo HTTPS a {}", tipo, correoDestino);
            } else {
                log.warn("Brevo rechazó el envío de correo {} a {} [HTTP {}]: {}", tipo, correoDestino, response.statusCode(), response.body());
            }
        } catch (Exception e) {
            log.warn("No se pudo enviar el correo {} vía Brevo HTTPS a {}: {}", tipo, correoDestino, e.getMessage());
        }
    }

    private String construirHtml2fa(String codigoOtp) {
        String codigoSeguro = escapeHtml(codigoOtp);

        return """
            <!DOCTYPE html>
            <html lang="es">
            <head>
              <meta charset="UTF-8">
              <meta name="viewport" content="width=device-width, initial-scale=1.0">
              <meta name="color-scheme" content="light dark">
              <meta name="supported-color-schemes" content="light dark">
              <title>Código de Verificación - GestoPago</title>
            </head>
            <body style="margin: 0; padding: 32px 14px; background-color: #F6F8F7; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #102018;">
              <table role="presentation" width="100%%" border="0" cellspacing="0" cellpadding="0" style="background-color: #F6F8F7;">
                <tr>
                  <td align="center">
                    <table role="presentation" width="100%%" border="0" cellspacing="0" cellpadding="0" style="max-width: 540px; background-color: #FFFFFF; border: 1px solid #C8D6CE; border-radius: 16px; overflow: hidden;">
                      
                      <!-- Encabezado con identidad GestoPago (#0F2A1D + acento #6B9071) -->
                      <tr>
                        <td style="background-color: #0F2A1D; border-bottom: 3px solid #6B9071; padding: 26px 28px; text-align: center;">
                          <div style="font-size: 22px; font-weight: 800; color: #FFFFFF; letter-spacing: 0.4px; margin: 0;">GestoPago</div>
                          <div style="font-size: 12px; color: #AEC3B0; margin-top: 4px; letter-spacing: 0.3px;">Plataforma de Pagos de Servicios y Comercio Digital</div>
                        </td>
                      </tr>

                      <!-- Cuerpo -->
                      <tr>
                        <td style="padding: 32px 28px 28px 28px; background-color: #FFFFFF; text-align: center;">
                          
                          <div style="display: inline-block; padding: 5px 14px; background-color: #EDF2EE; border: 1px solid #AEC3B0; border-radius: 20px; font-size: 11px; font-weight: 700; color: #375534; letter-spacing: 0.6px; text-transform: uppercase; margin-bottom: 16px;">
                            Verificación en Dos Pasos
                          </div>

                          <h1 style="margin: 0 0 10px 0; font-size: 21px; font-weight: 700; color: #0F2A1D;">
                            Código de Seguridad
                          </h1>
                          <p style="margin: 0 0 24px 0; font-size: 14px; line-height: 1.55; color: #4F6358;">
                            Ingresa el siguiente código único para confirmar tu inicio de sesión en <strong style="color: #0F2A1D;">GestoPago</strong>:
                          </p>

                          <!-- Recuadro seleccionable con un toque para copiar fácilmente -->
                          <table role="presentation" width="100%%" border="0" cellspacing="0" cellpadding="0" style="margin: 0 auto 14px auto; max-width: 340px;">
                            <tr>
                              <td align="center" style="background-color: #F6F8F7; border: 2px dashed #375534; border-radius: 14px; padding: 20px 16px;">
                                <div style="font-family: 'Courier New', Courier, monospace; font-size: 34px; font-weight: 800; letter-spacing: 10px; padding-left: 10px; color: #0F2A1D; user-select: all; -webkit-user-select: all; -moz-user-select: all; cursor: pointer;">%s</div>
                              </td>
                            </tr>
                          </table>

                          <!-- Indicador de copiado rápido -->
                          <div style="margin: 0 0 24px 0;">
                            <span style="display: inline-block; padding: 6px 14px; background-color: #EDF2EE; border: 1px solid #D6E0DA; border-radius: 8px; font-size: 12px; color: #375534;">
                              Toca o selecciona el código para copiarlo &middot; Código: <strong style="color: #0F2A1D; font-family: 'Courier New', Courier, monospace; user-select: all; -webkit-user-select: all;">%s</strong>
                            </span>
                          </div>

                          <!-- Aviso de vigencia y seguridad -->
                          <table role="presentation" width="100%%" border="0" cellspacing="0" cellpadding="0" style="margin: 0 0 24px 0;">
                            <tr>
                              <td style="background-color: #FFFBEB; border: 1px solid #FDE68A; border-left: 4px solid #D97706; border-radius: 8px; padding: 14px 16px; text-align: left;">
                                <p style="margin: 0; font-size: 12.5px; line-height: 1.5; color: #78350F;">
                                  <strong>Aviso de seguridad:</strong> Este código es de un solo uso y caduca en <strong>1 minuto con 30 segundos</strong>. No compartas este código con nadie.
                                </p>
                              </td>
                            </tr>
                          </table>

                          <!-- Pie de página -->
                          <div style="border-top: 1px solid #D6E0DA; padding-top: 18px; text-align: center;">
                            <p style="margin: 0 0 6px 0; font-size: 11.5px; color: #4F6358; line-height: 1.45;">
                              Si no solicitaste este acceso, te recomendamos cambiar tu contraseña de inmediato.
                            </p>
                            <p style="margin: 0; font-size: 11px; color: #819489;">
                              &copy; 2026 GestoPago &middot; Mensaje automático de seguridad
                            </p>
                          </div>

                        </td>
                      </tr>
                    </table>
                  </td>
                </tr>
              </table>
            </body>
            </html>
            """.formatted(codigoSeguro, codigoSeguro);
    }

    private String construirHtmlComprobante(ComprobantePagoResponse c, boolean esRechazado) {
        BigDecimal montoBase = c.getMonto() != null ? c.getMonto() : BigDecimal.ZERO;
        BigDecimal comision = c.getComision() != null ? c.getComision() : BigDecimal.ZERO;
        BigDecimal montoTotal = c.getTotalCobrado() != null ? c.getTotalCobrado() : montoBase;

        String montoTotalFmt = FORMATO_MONEDA.format(montoTotal);
        String montoBaseFmt = FORMATO_MONEDA.format(montoBase);
        String comisionFmt = FORMATO_MONEDA.format(comision);

        String fechaHora = c.getFechaOperacion() != null
                ? c.getFechaOperacion().format(FORMATO_FECHA)
                : LocalDateTime.now().format(FORMATO_FECHA);

        String servicio = escapeHtml(c.getServicio() != null && !c.getServicio().isBlank() ? c.getServicio() : "Servicio");
        String producto = escapeHtml(c.getProducto() != null && !c.getProducto().isBlank() ? c.getProducto() : "Estándar");

        String badgeStyle = esRechazado
                ? "background-color: #FEF2F2; border: 1px solid #FECACA; color: #B91C1C;"
                : "background-color: #ECFDF3; border: 1px solid #BBF7D0; color: #15803D;";
        String badgeTexto = esRechazado ? "OPERACIÓN RECHAZADA" : "PAGO CONFIRMADO";

        String montoHtml = esRechazado
                ? "<div style=\"font-size: 32px; font-weight: 800; color: #DC2626; text-decoration: line-through; margin: 6px 0 4px 0;\">$" + montoTotalFmt + " MXN</div>"
                  + "<div style=\"font-size: 12px; color: #B91C1C; margin-bottom: 12px;\">No se realizó ningún cargo a tu cuenta</div>"
                : "<div style=\"font-size: 32px; font-weight: 800; color: #0F2A1D; margin: 6px 0 12px 0;\">$" + montoTotalFmt + " MXN</div>";

        String estatusBadge = esRechazado
                ? "<span style=\"display: inline-block; padding: 3px 10px; background-color: #FEF2F2; border: 1px solid #FECACA; border-radius: 12px; color: #B91C1C; font-size: 11.5px; font-weight: 700;\">RECHAZADA</span>"
                : "<span style=\"display: inline-block; padding: 3px 10px; background-color: #ECFDF3; border: 1px solid #BBF7D0; border-radius: 12px; color: #15803D; font-size: 11.5px; font-weight: 700;\">APROBADA</span>";

        String numAutTexto = c.getNumAutorizacion() != null && !c.getNumAutorizacion().isBlank()
                ? c.getNumAutorizacion()
                : (esRechazado ? "No generada" : "N/A");
        String autorizacionValor = esRechazado
                ? "<span style=\"color: #B91C1C; font-weight: 700; font-family: 'Courier New', Courier, monospace;\">"
                  + escapeHtml(numAutTexto)
                  + "</span>"
                : "<span style=\"color: #15803D; font-weight: 700; font-family: 'Courier New', Courier, monospace;\">"
                  + escapeHtml(numAutTexto)
                  + "</span>";

        StringBuilder filasExtra = new StringBuilder();

        if (c.getFolio() != null && !c.getFolio().isBlank()) {
            filasExtra.append(construirFilaTabla("Folio del Proveedor", escapeHtml(c.getFolio()), "#102018", true));
        }

        String referencia = c.getReferencia() != null && !c.getReferencia().isBlank()
                ? c.getReferencia()
                : (c.getTelefono() != null && !c.getTelefono().isBlank() ? c.getTelefono() : null);
        if (referencia != null) {
            filasExtra.append(construirFilaTabla("Teléfono / Referencia", escapeHtml(referencia), "#102018", true));
        }

        if (c.getNumeroCuenta() != null && !c.getNumeroCuenta().isBlank()) {
            String cuentaEnmascarada = c.getNumeroCuenta().length() >= 4
                    ? "•••• " + c.getNumeroCuenta().substring(c.getNumeroCuenta().length() - 4)
                    : c.getNumeroCuenta();
            filasExtra.append(construirFilaTabla("Cuenta", escapeHtml(cuentaEnmascarada), "#102018", false));
        }

        if (comision.compareTo(BigDecimal.ZERO) > 0) {
            filasExtra.append(construirFilaTabla("Importe del Servicio", "$" + montoBaseFmt + " MXN", "#102018", false));
            filasExtra.append(construirFilaTabla("Comisión", "$" + comisionFmt + " MXN", "#102018", false));
        }

        if (!esRechazado && c.getSaldoDisponible() != null) {
            filasExtra.append(construirFilaTabla("Saldo Disponible Posterior", "$" + FORMATO_MONEDA.format(c.getSaldoDisponible()) + " MXN", "#0F2A1D", false));
        }

        String pinHtml = (c.getPin() != null && !c.getPin().isBlank())
                ? """
                  <table role="presentation" width="100%%" border="0" cellspacing="0" cellpadding="0" style="margin: 18px 0 0 0;">
                    <tr>
                      <td style="background-color: #0F2A1D; border: 1px solid #375534; border-radius: 12px; padding: 16px 18px; text-align: center;">
                        <div style="font-size: 11px; color: #E3EED4; font-weight: 700; letter-spacing: 0.8px; text-transform: uppercase;">PIN / Código Entregado</div>
                        <div style="font-family: 'Courier New', Courier, monospace; font-size: 24px; font-weight: 800; color: #FFFFFF; letter-spacing: 5px; margin-top: 6px; user-select: all; -webkit-user-select: all;">%s</div>
                        <div style="font-size: 11px; color: #AEC3B0; margin-top: 6px;">Toca o selecciona el código para copiarlo</div>
                      </td>
                    </tr>
                  </table>
                  """.formatted(escapeHtml(c.getPin()))
                : "";

        String mensajeEstadoHtml;
        if (esRechazado) {
            String motivo = (c.getMensaje() != null && !c.getMensaje().isBlank())
                    ? " Motivo: " + escapeHtml(c.getMensaje())
                    : "";
            mensajeEstadoHtml = """
                <table role="presentation" width="100%%" border="0" cellspacing="0" cellpadding="0" style="margin: 20px 0;">
                  <tr>
                    <td style="background-color: #FEF2F2; border: 1px solid #FECACA; border-left: 4px solid #DC2626; border-radius: 8px; padding: 14px 16px; text-align: left;">
                      <p style="margin: 0; font-size: 12.5px; line-height: 1.5; color: #991B1B;">
                        <strong>Operación rechazada:</strong> No se aplicó ningún cargo a tu cuenta.%s
                      </p>
                    </td>
                  </tr>
                </table>
                """.formatted(motivo);
        } else {
            mensajeEstadoHtml = """
                <table role="presentation" width="100%%" border="0" cellspacing="0" cellpadding="0" style="margin: 20px 0;">
                  <tr>
                    <td style="background-color: #ECFDF3; border: 1px solid #BBF7D0; border-left: 4px solid #15803D; border-radius: 8px; padding: 14px 16px; text-align: left;">
                      <p style="margin: 0; font-size: 12.5px; line-height: 1.5; color: #166534;">
                        <strong>Pago aplicado con éxito:</strong> Tu operación fue confirmada por el proveedor. Conserva este comprobante digital para futuras consultas o aclaraciones.
                      </p>
                    </td>
                  </tr>
                </table>
                """;
        }

        String leyendaHtml = (c.getLeyenda() != null && !c.getLeyenda().isBlank())
                ? """
                  <table role="presentation" width="100%%" border="0" cellspacing="0" cellpadding="0" style="margin: 0 0 18px 0;">
                    <tr>
                      <td style="background-color: #F6F8F7; border: 1px solid #D6E0DA; border-radius: 8px; padding: 12px 14px; text-align: left;">
                        <div style="font-size: 11px; font-weight: 700; color: #375534; text-transform: uppercase; letter-spacing: 0.4px; margin-bottom: 4px;">Leyenda del servicio</div>
                        <p style="margin: 0; font-size: 11.5px; color: #4F6358; line-height: 1.45;">%s</p>
                      </td>
                    </tr>
                  </table>
                  """.formatted(escapeHtml(c.getLeyenda()))
                : "";

        String folioOp = c.getIdTransaccion() != null ? "#" + c.getIdTransaccion() : "N/A";
        String upcVal = escapeHtml(c.getUpc() != null && !c.getUpc().isBlank() ? c.getUpc() : "N/A");

        return """
            <!DOCTYPE html>
            <html lang="es">
            <head>
              <meta charset="UTF-8">
              <meta name="viewport" content="width=device-width, initial-scale=1.0">
              <meta name="color-scheme" content="light dark">
              <meta name="supported-color-schemes" content="light dark">
              <title>Comprobante de Operación - GestoPago</title>
            </head>
            <body style="margin: 0; padding: 32px 14px; background-color: #F6F8F7; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #102018;">
              <table role="presentation" width="100%%" border="0" cellspacing="0" cellpadding="0" style="background-color: #F6F8F7;">
                <tr>
                  <td align="center">
                    <table role="presentation" width="100%%" border="0" cellspacing="0" cellpadding="0" style="max-width: 560px; background-color: #FFFFFF; border: 1px solid #C8D6CE; border-radius: 16px; overflow: hidden;">
                      
                      <!-- Encabezado Corporativo GestoPago -->
                      <tr>
                        <td style="background-color: #0F2A1D; border-bottom: 3px solid #6B9071; padding: 24px 28px; text-align: center;">
                          <div style="font-size: 21px; font-weight: 800; color: #FFFFFF; letter-spacing: 0.4px;">GestoPago</div>
                          <div style="font-size: 12px; color: #AEC3B0; margin-top: 4px;">Comprobante Digital de Operación</div>
                        </td>
                      </tr>

                      <!-- Contenido -->
                      <tr>
                        <td style="padding: 28px 26px 24px 26px; background-color: #FFFFFF; text-align: center;">
                          
                          <!-- Etiqueta de Estado -->
                          <div style="display: inline-block; padding: 5px 14px; %s border-radius: 20px; font-size: 11px; font-weight: 700; letter-spacing: 0.6px; margin-bottom: 12px;">
                            %s
                          </div>

                          <!-- Monto, Servicio y Producto -->
                          %s
                          <div style="font-size: 18px; font-weight: 700; color: #0F2A1D; margin-top: 2px;">%s</div>
                          <div style="display: inline-block; margin-top: 6px; padding: 4px 12px; background-color: #EDF2EE; border: 1px solid #D6E0DA; border-radius: 16px; font-size: 12px; color: #375534; font-weight: 500;">
                            %s
                          </div>

                          <!-- PIN opcional -->
                          %s

                          <!-- Tabla de Detalles -->
                          <table role="presentation" width="100%%" border="0" cellspacing="0" cellpadding="0" style="margin-top: 22px; background-color: #F6F8F7; border: 1px solid #D6E0DA; border-radius: 12px;">
                            <tr>
                              <td style="padding: 14px 18px;">
                                <table role="presentation" width="100%%" border="0" cellspacing="0" cellpadding="0" style="border-collapse: collapse; font-size: 13px;">
                                  <tr>
                                    <td style="padding: 9px 0; color: #4F6358; border-bottom: 1px solid #D6E0DA; text-align: left;">Folio de Operación</td>
                                    <td style="padding: 9px 0; color: #102018; font-weight: 700; border-bottom: 1px solid #D6E0DA; text-align: right;">%s</td>
                                  </tr>
                                  <tr>
                                    <td style="padding: 9px 0; color: #4F6358; border-bottom: 1px solid #D6E0DA; text-align: left;">Llave de Transacción (UPC)</td>
                                    <td style="padding: 9px 0; color: #375534; font-weight: 700; border-bottom: 1px solid #D6E0DA; text-align: right; font-family: 'Courier New', Courier, monospace; user-select: all; -webkit-user-select: all;">%s</td>
                                  </tr>
                                  <tr>
                                    <td style="padding: 9px 0; color: #4F6358; border-bottom: 1px solid #D6E0DA; text-align: left;">No. de Autorización</td>
                                    <td style="padding: 9px 0; border-bottom: 1px solid #D6E0DA; text-align: right;">%s</td>
                                  </tr>
                                  %s
                                  <tr>
                                    <td style="padding: 9px 0; color: #4F6358; border-bottom: 1px solid #D6E0DA; text-align: left;">Fecha y Hora</td>
                                    <td style="padding: 9px 0; color: #102018; font-weight: 600; border-bottom: 1px solid #D6E0DA; text-align: right;">%s</td>
                                  </tr>
                                  <tr>
                                    <td style="padding: 9px 0; color: #4F6358; text-align: left;">Estatus</td>
                                    <td style="padding: 9px 0; text-align: right;">%s</td>
                                  </tr>
                                </table>
                              </td>
                            </tr>
                          </table>

                          <!-- Mensaje de Estado -->
                          %s

                          <!-- Leyenda del proveedor (si existe) -->
                          %s

                          <!-- Pie de página -->
                          <div style="border-top: 1px solid #D6E0DA; padding-top: 16px; text-align: center;">
                            <p style="margin: 0 0 4px 0; font-size: 11.5px; color: #4F6358;">
                              Este comprobante fue enviado automáticamente desde tu cuenta de GestoPago.
                            </p>
                            <p style="margin: 0; font-size: 11px; color: #819489;">
                              &copy; 2026 GestoPago &middot; Todos los derechos reservados
                            </p>
                          </div>

                        </td>
                      </tr>
                    </table>
                  </td>
                </tr>
              </table>
            </body>
            </html>
            """.formatted(
                badgeStyle,
                badgeTexto,
                montoHtml,
                servicio,
                producto,
                pinHtml,
                folioOp,
                upcVal,
                autorizacionValor,
                filasExtra.toString(),
                fechaHora,
                estatusBadge,
                mensajeEstadoHtml,
                leyendaHtml
        );
    }

    private String construirFilaTabla(String etiqueta, String valor, String colorValor, boolean monospace) {
        String font = monospace ? "font-family: 'Courier New', Courier, monospace;" : "";
        return "<tr>"
                + "<td style=\"padding: 9px 0; color: #4F6358; border-bottom: 1px solid #D6E0DA; text-align: left;\">" + etiqueta + "</td>"
                + "<td style=\"padding: 9px 0; color: " + colorValor + "; font-weight: 600; border-bottom: 1px solid #D6E0DA; text-align: right; " + font + "\">" + valor + "</td>"
                + "</tr>";
    }

    private String escapeHtml(String input) {
        if (input == null) return "";
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
