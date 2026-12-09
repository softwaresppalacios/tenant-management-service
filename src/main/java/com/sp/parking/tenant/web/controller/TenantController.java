package com.sp.parking.tenant.web.controller;

import com.sp.parking.tenant.infraestructure.client.AuditClient;
import com.sp.parking.tenant.application.mapper.TenantMapper;
import com.sp.parking.tenant.application.service.AuthService;
import com.sp.parking.tenant.application.service.TenantService;
import com.sp.parking.tenant.domain.model.MembershipRole;
import com.sp.parking.tenant.domain.model.Tenant;
import com.sp.parking.tenant.domain.model.UserAccount;
import com.sp.parking.tenant.web.dto.TenantDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tenants")
@RequiredArgsConstructor
public class TenantController {
  private final TenantService tenantService;
  private final AuthService authService;
  private final TenantMapper mapper;
  private final AuditClient auditClient;

  /** Parqueaderos del usuario en sesion. */
  @GetMapping
  public List<TenantResponse> mine(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
    return tenantService.findForUser(authService.requireUser(AuthController.bearerToken(authorization)));
  }

  /** El usuario en sesion queda como propietario del parqueadero creado. */
  @PostMapping
  @Transactional
  public TenantResponse create(
    @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
    @Valid @RequestBody CreateTenantRequest request
  ) {
    UserAccount owner = authService.requireUser(AuthController.bearerToken(authorization));
    Tenant tenant = tenantService.createTenant(request.name(), request.branchAddress());
    authService.grantAccess(owner, tenant, MembershipRole.OWNER);
    return mapper.toResponse(tenant);
  }

  /**
   * Elimina el parqueadero (propietario o super administrador). El cuerpo trae el nombre escrito por el usuario
   * como confirmacion; si no coincide no se elimina.
   */
  @PostMapping("/{tenantUuid}/delete")
  public void delete(
    @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
    @PathVariable("tenantUuid") UUID tenantUuid,
    @Valid @RequestBody DeleteTenantRequest request
  ) {
    UserAccount user = authService.requireOwnerOrPlatformAdmin(AuthController.bearerToken(authorization), tenantUuid);
    Tenant deleted = tenantService.deleteTenant(tenantUuid, request.confirmName(), user.getEmail());
    // Se registra con la sesion de quien lo elimino; despues de esto el parqueadero ya no acepta mas registros.
    auditClient.record(tenantUuid, authorization, "TENANT_DELETE", "TENANT", deleted.getName(),
      "Parqueadero eliminado por " + user.getFullName() + (authService.isPlatformAdminUser(user) ? " (super administrador)" : " (propietario)"));
  }

  @GetMapping("/{tenantUuid}/branches/{branchUuid}/configuration")
  public BranchResponse branchConfiguration(
    @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
    @PathVariable("tenantUuid") UUID tenantUuid,
    @PathVariable("branchUuid") UUID branchUuid
  ) {
    authService.requireMembership(AuthController.bearerToken(authorization), tenantUuid);
    return tenantService.getBranchConfiguration(tenantUuid, branchUuid);
  }

  @PutMapping("/{tenantUuid}/branches/{branchUuid}/configuration")
  public BranchResponse updateBranchConfiguration(
    @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
    @PathVariable("tenantUuid") UUID tenantUuid,
    @PathVariable("branchUuid") UUID branchUuid,
    @Valid @RequestBody BranchConfigurationRequest request
  ) {
    authService.requireRole(AuthController.bearerToken(authorization), tenantUuid, MembershipRole.OWNER, MembershipRole.ADMIN);
    BranchResponse saved = tenantService.updateBranchConfiguration(tenantUuid, branchUuid, request);
    auditClient.record(tenantUuid, authorization, "BRANCH_UPDATE", "BRANCH", saved.name(), String.join(" · ",
      "Carros " + saved.carCapacity(), "Motos " + saved.motorcycleCapacity(),
      "Llaves " + saved.keyRackCapacity(), "Cascos " + saved.helmetLockerCapacity(),
      saved.manageResources() ? "Asignación de espacios activa" : "Sin asignación de espacios"));
    return saved;
  }
}
