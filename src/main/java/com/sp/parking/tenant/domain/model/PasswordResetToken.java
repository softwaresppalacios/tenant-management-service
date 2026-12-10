package com.sp.parking.tenant.domain.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

/** Enlace de "Olvidaste tu contraseña". Solo se guarda el hash SHA-256 del token; sirve una sola vez y vence pronto. */
@Entity
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class PasswordResetToken {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  @Column(nullable = false, unique = true, length = 64)
  private String tokenHash;
  @ManyToOne(optional = false, fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id")
  private UserAccount user;
  @Column(nullable = false)
  private Instant createdAt;
  @Column(nullable = false)
  private Instant expiresAt;
  private Instant usedAt;

  public boolean isValid(Instant now) {
    return usedAt == null && expiresAt.isAfter(now);
  }
}
