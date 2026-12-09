package com.sp.parking.tenant.web.controller;

import com.sp.parking.tenant.application.service.AuthService;
import com.sp.parking.tenant.domain.model.MembershipRole;
import com.sp.parking.tenant.domain.model.TenantMembership;
import com.sp.parking.tenant.domain.model.TenantStatus;
import com.sp.parking.tenant.domain.repository.TenantMembershipRepository;
import com.sp.parking.tenant.domain.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/** Datos de todos los parqueaderos para el panel del super administrador de la plataforma. */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class PlatformAdminController {
  private final AuthService authService;
  private final TenantRepository tenantRepository;
  private final TenantMembershipRepository membershipRepository;

  /** Un parqueadero con su propietario, para cruzarlo con su suscripcion. */
  public record AdminTenant(UUID uuid, String name, String status, Instant createdAt, int branches, int members,
                            String ownerName, String ownerEmail, String ownerPhone) {}

  @GetMapping("/tenants")
  @Transactional(readOnly = true)
  public List<AdminTenant> tenants(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
    authService.requirePlatformAdmin(AuthController.bearerToken(authorization));
    Map<Long, List<TenantMembership>> byTenant = membershipRepository.findAllWithUserAndTenant().stream()
      .collect(Collectors.groupingBy(membership -> membership.getTenant().getId()));
    return tenantRepository.findAll().stream()
      // Los eliminados ya no se administran (sus registros quedan en la base de datos).
      .filter(tenant -> tenant.getStatus() != TenantStatus.DELETED)
      .sorted(Comparator.comparing(tenant -> tenant.getCreatedAt() == null ? Instant.EPOCH : tenant.getCreatedAt(), Comparator.reverseOrder()))
      .map(tenant -> {
        List<TenantMembership> members = byTenant.getOrDefault(tenant.getId(), List.of());
        TenantMembership owner = members.stream().filter(m -> m.getRole() == MembershipRole.OWNER).findFirst().orElse(null);
        String phone = tenant.getBranches().isEmpty() ? null : tenant.getBranches().get(0).getPhone();
        return new AdminTenant(tenant.getUuid(), tenant.getName(), tenant.getStatus() == null ? null : tenant.getStatus().name(),
          tenant.getCreatedAt(), tenant.getBranches().size(), members.size(),
          owner == null ? null : owner.getUser().getFullName(), owner == null ? null : owner.getUser().getEmail(), phone);
      })
      .toList();
  }
}
