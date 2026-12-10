package com.sp.parking.tenant.web.controller;

import com.sp.parking.tenant.application.service.AuthService;
import com.sp.parking.tenant.application.service.PasswordResetService;
import com.sp.parking.tenant.web.dto.AuthDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
  private final AuthService authService;
  private final PasswordResetService passwordResetService;

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
    return authService.register(request);
  }

  @PostMapping("/login")
  public AuthResponse login(@Valid @RequestBody LoginRequest request) {
    return authService.login(request);
  }

  /** Entrar con Google. 404 si el correo aun no tiene cuenta: la web pide entonces los datos del parqueadero. */
  @PostMapping("/google")
  public AuthResponse google(@Valid @RequestBody GoogleLoginRequest request) {
    return authService.loginWithGoogle(request);
  }

  @PostMapping("/google/register")
  @ResponseStatus(HttpStatus.CREATED)
  public AuthResponse googleRegister(@Valid @RequestBody GoogleRegisterRequest request) {
    return authService.registerWithGoogle(request);
  }

  /** Envia el enlace de recuperacion si el correo tiene cuenta. Responde 204 siempre. */
  @PostMapping("/forgot-password")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
    passwordResetService.requestReset(request);
  }

  /** 204 si el enlace sirve; 400 si no existe, ya se uso o vencio. */
  @PostMapping("/reset-password/check")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void checkResetToken(@RequestBody(required = false) java.util.Map<String, String> body) {
    passwordResetService.validate(body == null ? null : body.get("token"));
  }

  @PostMapping("/reset-password")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
    passwordResetService.resetPassword(request);
  }

  @GetMapping("/me")
  public MeResponse me(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
    return authService.me(bearerToken(authorization));
  }

  @PostMapping("/change-password")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void changePassword(
    @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
    @Valid @RequestBody ChangePasswordRequest request
  ) {
    authService.changePassword(bearerToken(authorization), request);
  }

  @PostMapping("/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void logout(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
    authService.logout(bearerToken(authorization));
  }

  public static String bearerToken(String authorization) {
    if (authorization == null || !authorization.regionMatches(true, 0, "Bearer ", 0, 7)) return null;
    return authorization.substring(7).trim();
  }
}
