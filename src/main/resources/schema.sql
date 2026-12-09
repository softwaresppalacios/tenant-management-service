CREATE SCHEMA IF NOT EXISTS tenant_management_service;

-- Estado DELETED (parqueadero eliminado): Hibernate creo la restriccion con los estados de antes (ACTIVE, SUSPENDED).
ALTER TABLE IF EXISTS tenant_management_service.tenant DROP CONSTRAINT IF EXISTS tenant_status_check;
