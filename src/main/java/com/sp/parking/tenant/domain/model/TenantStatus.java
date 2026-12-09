package com.sp.parking.tenant.domain.model;

public enum TenantStatus {
  ACTIVE,
  SUSPENDED,
  /** Eliminado por su propietario o por el super administrador: nadie vuelve a entrar. Sus tickets y cobros se conservan. */
  DELETED
}

