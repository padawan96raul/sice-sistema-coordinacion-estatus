-- SICE · V6: al dar de baja un proyecto también se dan de baja sus destinatarios, integrantes en copia y días de envío.
--
-- Decisión del responsable (29/12/2026, mejora 6). Desde esta versión lo hace mssice-proyectos en la misma transacción que la
-- baja del proyecto. Esta migración aplica la misma regla a los proyectos que ya estaban de baja, con la hora de la baja del
-- proyecto y cve_usuario_baja = 'MIGRACION' (como la V5). Solo cambia datos: no toca estructura, índices ni permisos.
-- Es idempotente: sin proyectos de baja con dependientes vigentes, no actualiza nada.

UPDATE estatus.sicet_destinatario d
   SET stp_baja = p.stp_baja,
       cve_usuario_baja = 'MIGRACION'
  FROM estatus.sicet_proyecto p
 WHERE p.id_proyecto = d.id_proyecto
   AND p.stp_baja IS NOT NULL
   AND d.stp_baja IS NULL;

UPDATE estatus.sicet_integrante n
   SET stp_baja = p.stp_baja,
       cve_usuario_baja = 'MIGRACION'
  FROM estatus.sicet_proyecto p
 WHERE p.id_proyecto = n.id_proyecto
   AND p.stp_baja IS NOT NULL
   AND n.stp_baja IS NULL;

UPDATE estatus.sicet_dia_envio e
   SET stp_baja = p.stp_baja,
       cve_usuario_baja = 'MIGRACION'
  FROM estatus.sicet_proyecto p
 WHERE p.id_proyecto = e.id_proyecto
   AND p.stp_baja IS NOT NULL
   AND e.stp_baja IS NULL;
