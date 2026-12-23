-- SICE: retención de filas dadas de baja (recomendación R-04 de la revisión DBA). PROPUESTA.
--
-- Por qué existe:
--   * Con baja lógica, «borrar todo y reinsertar» (sincronizar TFS, guardar frases) hace crecer las tablas sin límite.
--   * El microservicio hace upsert y da de baja solo lo que ya no llega. Aun así, las bajas se acumulan.
--   * El usuario app no tiene DELETE (BD-USR-03). Por eso esta purga la corre el owner, programada por el DBA.
--
-- Qué borra:
--   * Solo filas con stp_baja más antigua que :dias días, en tablas que se regeneran.
--   * No toca el historial ni las tablas maestras:
--     sicet_envio, sicet_estatus_semanal, sicet_evaluacion, sicet_proyecto, sicet_cuenta, sicet_contacto.
--   * El orden va de hijos a padres. La baja de un proyecto ya dio de baja a sus hijos (H-12).
--
-- [POR DEFINIR] Días de retención. Lo decide el responsable del sistema y se anota en sicep_parametro
--   dias_retencion_baja.
--
-- No va en las migraciones de Flyway: es mantenimiento, no esquema.
-- Uso (DBA, con el owner):  psql -h <servidor> -U sice<amb>owner -d sicesd<amb> -v dias=<n> -f retencion-bajas.sql

\set ON_ERROR_STOP on
\if :{?dias}
\else
  \echo 'Falta -v dias=<n>'
  \quit
\endif

BEGIN;
DELETE FROM estatus.sicet_item_tfs         WHERE stp_baja < CURRENT_TIMESTAMP - make_interval(days => :dias);
DELETE FROM estatus.sicet_tarea            WHERE stp_baja < CURRENT_TIMESTAMP - make_interval(days => :dias);
DELETE FROM estatus.sicet_avance_caso_area WHERE stp_baja < CURRENT_TIMESTAMP - make_interval(days => :dias);
DELETE FROM estatus.sicet_frase            WHERE stp_baja < CURRENT_TIMESTAMP - make_interval(days => :dias);
DELETE FROM estatus.sicet_respaldo         WHERE stp_baja < CURRENT_TIMESTAMP - make_interval(days => :dias);
DELETE FROM estatus.sicet_dia_envio        WHERE stp_baja < CURRENT_TIMESTAMP - make_interval(days => :dias);
DELETE FROM estatus.sicet_destinatario     WHERE stp_baja < CURRENT_TIMESTAMP - make_interval(days => :dias);
DELETE FROM estatus.sicet_estado_disenado  WHERE stp_baja < CURRENT_TIMESTAMP - make_interval(days => :dias);
DELETE FROM estatus.sicet_integrante       WHERE stp_baja < CURRENT_TIMESTAMP - make_interval(days => :dias);
COMMIT;
