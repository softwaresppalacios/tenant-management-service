package com.sp.parking.tenant.infraestructure.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import java.util.Set;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

/**
 * Valida el ID token (JWT) que entrega el boton "Iniciar sesion con Google" en la web:
 * firma con las llaves publicas de Google (se descargan y se guardan en cache), emisor,
 * audiencia (nuestro ID de cliente), vigencia y que Google haya verificado el correo.
 */
@Component
public class GoogleTokenVerifier {
  private static final String JWKS_URI = "https://www.googleapis.com/oauth2/v3/certs";
  private static final Set<String> ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");

  private final JwtDecoder decoder;

  public GoogleTokenVerifier(@Value("${app.google-client-id:}") String clientId) {
    NimbusJwtDecoder nimbus = NimbusJwtDecoder.withJwkSetUri(JWKS_URI).build();
    OAuth2TokenValidator<Jwt> issuer = jwt -> ISSUERS.contains(String.valueOf(jwt.getClaims().get("iss")))
      ? OAuth2TokenValidatorResult.success()
      : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Emisor no valido", null));
    OAuth2TokenValidator<Jwt> audience = jwt -> !clientId.isBlank() && jwt.getAudience() != null && jwt.getAudience().contains(clientId)
      ? OAuth2TokenValidatorResult.success()
      : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "El token no es para esta aplicacion", null));
    nimbus.setJwtValidator(new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(), issuer, audience));
    this.decoder = nimbus;
  }

  public record GoogleProfile(String email, String name) {}

  public GoogleProfile verify(String credential) {
    if (credential == null || credential.isBlank()) {
      throw new ResponseStatusException(UNAUTHORIZED, "No se recibio la respuesta de Google");
    }
    Jwt jwt;
    try {
      jwt = decoder.decode(credential);
    } catch (org.springframework.security.oauth2.jwt.BadJwtException ex) {
      // Firma, emisor, audiencia o vigencia no validos (JwtValidationException tambien es BadJwtException).
      throw new ResponseStatusException(UNAUTHORIZED, "No se pudo validar tu cuenta de Google; intenta de nuevo");
    } catch (JwtException ex) {
      // Error de red al descargar las llaves de Google.
      throw new ResponseStatusException(SERVICE_UNAVAILABLE, "No se pudo contactar a Google; intenta de nuevo en un momento");
    }
    Object verified = jwt.getClaims().get("email_verified");
    String email = jwt.getClaimAsString("email");
    if (email == null || email.isBlank() || !(Boolean.TRUE.equals(verified) || "true".equals(String.valueOf(verified)))) {
      throw new ResponseStatusException(UNAUTHORIZED, "Tu cuenta de Google no tiene un correo verificado");
    }
    String name = jwt.getClaimAsString("name");
    return new GoogleProfile(email, name == null || name.isBlank() ? email : name);
  }
}
