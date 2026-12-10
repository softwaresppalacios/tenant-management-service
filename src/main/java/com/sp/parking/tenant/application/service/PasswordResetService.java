package com.sp.parking.tenant.application.service;

import com.sp.parking.tenant.domain.model.PasswordResetToken;
import com.sp.parking.tenant.domain.model.UserAccount;
import com.sp.parking.tenant.domain.repository.PasswordResetTokenRepository;
import com.sp.parking.tenant.domain.repository.UserAccountRepository;
import com.sp.parking.tenant.domain.repository.UserSessionRepository;
import com.sp.parking.tenant.infraestructure.client.EmailClient;
import com.sp.parking.tenant.web.dto.AuthDtos.ForgotPasswordRequest;
import com.sp.parking.tenant.web.dto.AuthDtos.ResetPasswordRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

/** "Olvidaste tu contraseña": envia un enlace de un solo uso al correo y permite poner una clave nueva. */
@Service
@RequiredArgsConstructor
public class PasswordResetService {
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final String INVALID_LINK = "El enlace no es válido o ya venció. Pide uno nuevo desde \"¿Olvidaste tu contraseña?\"";
  /** Maximo de correos de recuperacion por usuario en una hora. */
  private static final int MAX_PER_HOUR = 5;

  private final UserAccountRepository userRepository;
  private final PasswordResetTokenRepository tokenRepository;
  private final UserSessionRepository sessionRepository;
  private final PasswordEncoder passwordEncoder;
  private final EmailClient emailClient;

  /** Direccion publica de la web, para armar el enlace del correo. */
  @Value("${app.web-url:http://localhost:4200}")
  private String webUrl;

  @Value("${auth.password-reset-minutes:30}")
  private long validMinutes;

  /** Siempre responde igual (exista o no el correo) para no revelar que cuentas existen. */
  @Transactional
  public void requestReset(ForgotPasswordRequest request) {
    String email = AuthService.normalizeEmail(request.email());
    UserAccount user = userRepository.findByEmail(email).filter(UserAccount::isActive).orElse(null);
    if (user == null) return;
    Instant now = Instant.now();
    if (tokenRepository.countByUserIdAndCreatedAtAfter(user.getId(), now.minus(Duration.ofHours(1))) >= MAX_PER_HOUR) return;

    tokenRepository.invalidateAll(user.getId(), now);
    String token = newToken();
    tokenRepository.save(PasswordResetToken.builder()
      .tokenHash(hash(token))
      .user(user)
      .createdAt(now)
      .expiresAt(now.plus(Duration.ofMinutes(validMinutes)))
      .build());

    String link = webUrl.replaceAll("/+$", "") + "/restablecer-clave?token=" + token;
    String firstName = user.getFullName().trim().split("\\s+")[0];
    emailClient.sendAsync(user.getEmail(), "Restablece tu contraseña de SP Parqueaderos",
      html(HtmlUtils.htmlEscape(firstName), link), text(firstName, link));
  }

  /** Revisa el enlace antes de mostrar el formulario (la web avisa de una vez si ya vencio). */
  @Transactional(readOnly = true)
  public void validate(String token) {
    find(token);
  }

  @Transactional
  public void resetPassword(ResetPasswordRequest request) {
    PasswordResetToken reset = find(request.token());
    UserAccount user = reset.getUser();
    Instant now = Instant.now();
    user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
    user.setMustChangePassword(false);
    reset.setUsedAt(now);
    tokenRepository.invalidateAll(user.getId(), now);
    // Quien tuviera la sesion abierta (por ejemplo con la clave robada) queda fuera.
    sessionRepository.revokeAll(user.getId(), now);
  }

  private PasswordResetToken find(String token) {
    if (token == null || token.isBlank()) throw new ResponseStatusException(BAD_REQUEST, INVALID_LINK);
    return tokenRepository.findByTokenHashWithUser(hash(token.trim()))
      .filter(item -> item.isValid(Instant.now()) && item.getUser().isActive())
      .orElseThrow(() -> new ResponseStatusException(BAD_REQUEST, INVALID_LINK));
  }

  private String html(String firstName, String link) {
    String safeLink = HtmlUtils.htmlEscape(link);
    return """
      <div style="font-family:Arial,Helvetica,sans-serif;background:#F8FAFC;padding:32px 12px">
        <div style="max-width:480px;margin:0 auto;background:#ffffff;border-radius:14px;padding:32px;border:1px solid #E2E8F0">
          <div style="font-size:22px;font-weight:800;letter-spacing:1px;color:#1a1a1a">
            <span style="color:#DC2626">SP</span> PARQUEADEROS
          </div>
          <h2 style="color:#1a1a1a;font-size:20px;margin:24px 0 8px">Hola %s,</h2>
          <p style="color:#475569;font-size:15px;line-height:1.5">
            Recibimos una solicitud para restablecer la contraseña de tu cuenta. Pulsa el botón para crear una nueva:
          </p>
          <p style="text-align:center;margin:28px 0">
            <a href="%s" style="background:#DC2626;color:#ffffff;text-decoration:none;font-weight:700;padding:14px 28px;border-radius:10px;display:inline-block">
              Restablecer contraseña
            </a>
          </p>
          <p style="color:#64748B;font-size:13px;line-height:1.5">
            El enlace sirve una sola vez y vence en %d minutos. Si no fuiste tú, ignora este correo: tu contraseña no cambia.
          </p>
          <p style="color:#94A3B8;font-size:12px;word-break:break-all">Si el botón no funciona, copia este enlace en tu navegador:<br>%s</p>
        </div>
      </div>
      """.formatted(firstName, safeLink, validMinutes, safeLink);
  }

  private String text(String firstName, String link) {
    return "Hola " + firstName + ",\n\nPara restablecer la contraseña de SP Parqueaderos abre este enlace (sirve una vez y vence en "
      + validMinutes + " minutos):\n" + link + "\n\nSi no fuiste tú, ignora este correo.";
  }

  private static String newToken() {
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static String hash(String token) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 no disponible", ex);
    }
  }
}
