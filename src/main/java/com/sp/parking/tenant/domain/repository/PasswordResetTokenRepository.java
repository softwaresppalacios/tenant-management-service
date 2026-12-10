package com.sp.parking.tenant.domain.repository;

import com.sp.parking.tenant.domain.model.PasswordResetToken;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
  @Query("select t from PasswordResetToken t join fetch t.user where t.tokenHash = :tokenHash")
  Optional<PasswordResetToken> findByTokenHashWithUser(String tokenHash);

  /** Cuantos enlaces se pidieron para el usuario desde cierta hora (limite contra abuso). */
  long countByUserIdAndCreatedAtAfter(Long userId, Instant since);

  /** Al pedir un enlace nuevo o cambiar la clave, los anteriores dejan de servir. */
  @Modifying
  @Query("update PasswordResetToken t set t.usedAt = :now where t.user.id = :userId and t.usedAt is null")
  int invalidateAll(Long userId, Instant now);
}
