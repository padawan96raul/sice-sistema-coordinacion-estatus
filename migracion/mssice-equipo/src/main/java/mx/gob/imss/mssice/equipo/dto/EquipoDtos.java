package mx.gob.imss.mssice.equipo.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** DTOs del tablero del equipo. Todos en snake_case con @JsonProperty, como el resto de SICE. */
public final class EquipoDtos {

    private EquipoDtos() {
    }

    public record ResumenEquipoDto(
            @JsonProperty("kpi") KpiEquipoDto kpi,
            @JsonProperty("operativos") List<OperativoEquipoDto> operativos,
            @JsonProperty("proyectos") List<ProyectoEquipoDto> proyectos,
            @JsonProperty("sprints") List<SprintDto> sprints,
            @JsonProperty("alertas") AlertasDto alertas,
            @JsonProperty("num_aviso_horas") int numAvisoHoras) {
    }

    public record KpiEquipoDto(
            @JsonProperty("num_operativos") int numOperativos,
            @JsonProperty("num_proyectos_activos") int numProyectosActivos,
            @JsonProperty("por_avance") int porAvance,
            @JsonProperty("num_hallazgos_abiertos") int numHallazgosAbiertos,
            @JsonProperty("num_hallazgos_cerrados") int numHallazgosCerrados,
            @JsonProperty("por_hallazgos_cerrados") int porHallazgosCerrados,
            @JsonProperty("num_envios_semana") int numEnviosSemana,
            @JsonProperty("num_errores") int numErrores,
            @JsonProperty("num_alertas") int numAlertas) {
    }

    public record OperativoEquipoDto(
            @JsonProperty("cve_cuenta") String cveCuenta,
            @JsonProperty("nom_cuenta") String nomCuenta,
            @JsonProperty("ref_correo") String refCorreo,
            @JsonProperty("num_proyectos") int numProyectos,
            @JsonProperty("num_activos") int numActivos,
            /** Promedio del avance de sus proyectos activos; nulo si no tiene activos. */
            @JsonProperty("por_avance") Integer porAvance,
            @JsonProperty("num_hallazgos_abiertos") int numHallazgosAbiertos,
            @JsonProperty("stp_ultimo_envio") Instant stpUltimoEnvio,
            @JsonProperty("num_errores") int numErrores) {
    }

    public record ProyectoEquipoDto(
            @JsonProperty("id_proyecto") Long idProyecto,
            @JsonProperty("nom_proyecto") String nomProyecto,
            @JsonProperty("cve_cuenta") String cveCuenta,
            @JsonProperty("nom_cuenta") String nomCuenta,
            @JsonProperty("ind_activo") boolean indActivo,
            @JsonProperty("nom_sprint") String nomSprint,
            /** hu, cp o tareas. */
            @JsonProperty("cve_fuente_avance") String cveFuenteAvance,
            @JsonProperty("num_avance_hechas") int numAvanceHechas,
            @JsonProperty("num_avance_total") int numAvanceTotal,
            @JsonProperty("por_avance") int porAvance,
            @JsonProperty("num_hallazgos") int numHallazgos,
            @JsonProperty("num_hallazgos_abiertos") int numHallazgosAbiertos,
            @JsonProperty("stp_ultimo_envio") Instant stpUltimoEnvio,
            @JsonProperty("ind_ultimo_sin_cambios") boolean indUltimoSinCambios,
            @JsonProperty("stp_proximo_envio") OffsetDateTime stpProximoEnvio,
            /** El estatus capturado es el mismo que el del último envío. */
            @JsonProperty("ind_sin_actualizar") boolean indSinActualizar,
            /** enviado_sin_cambios, por_enviar_sin_cambios o nulo. */
            @JsonProperty("cve_alerta") String cveAlerta) {
    }

    public record SprintDto(
            @JsonProperty("nom_sprint") String nomSprint,
            @JsonProperty("num_proyectos") int numProyectos,
            @JsonProperty("por_avance") int porAvance,
            @JsonProperty("num_hallazgos_abiertos") int numHallazgosAbiertos,
            @JsonProperty("num_hallazgos_cerrados") int numHallazgosCerrados) {
    }

    public record AlertasDto(
            /** El último correo salió sin cambios respecto al anterior. */
            @JsonProperty("sin_cambios") List<AlertaDto> sinCambios,
            /** Saldrá pronto (dentro de num_aviso_horas) y el estatus no se ha actualizado. */
            @JsonProperty("por_enviar") List<AlertaDto> porEnviar,
            /** Su contraseña del Instituto no sirve: su TFS y su envío semanal automático no salen hasta que la capture. */
            @JsonProperty("conexion") List<AlertaConexionDto> conexion,
            /** Su estatus no salió: el último intento quedó en error o el envío programado de hoy se perdió (29/12/2026). */
            @JsonProperty("no_salieron") List<AlertaNoSalioDto> noSalieron) {
    }

    public record AlertaNoSalioDto(
            @JsonProperty("id_proyecto") Long idProyecto,
            @JsonProperty("nom_proyecto") String nomProyecto,
            @JsonProperty("cve_cuenta") String cveCuenta,
            @JsonProperty("nom_cuenta") String nomCuenta,
            /** error o sin_registro. */
            @JsonProperty("cve_motivo") String cveMotivo,
            @JsonProperty("stp_intento") Instant stpIntento,
            @JsonProperty("ref_hora_envio") String refHoraEnvio,
            @JsonProperty("des_detalle") String desDetalle) {
    }

    public record AlertaConexionDto(
            @JsonProperty("cve_cuenta") String cveCuenta,
            @JsonProperty("nom_cuenta") String nomCuenta,
            /** sin_capturar, rechazada o vencida. */
            @JsonProperty("cve_estado") String cveEstado,
            @JsonProperty("stp_desde") Instant stpDesde,
            @JsonProperty("num_proyectos_activos") int numProyectosActivos) {
    }

    public record AlertaDto(
            @JsonProperty("id_proyecto") Long idProyecto,
            @JsonProperty("nom_proyecto") String nomProyecto,
            @JsonProperty("cve_cuenta") String cveCuenta,
            @JsonProperty("nom_cuenta") String nomCuenta,
            @JsonProperty("stp_envio") Instant stpEnvio,
            @JsonProperty("des_asunto") String desAsunto,
            @JsonProperty("stp_proximo_envio") OffsetDateTime stpProximoEnvio,
            @JsonProperty("fec_ultimo_envio") LocalDate fecUltimoEnvio) {
    }

    public record IncidenciaDto(
            @JsonProperty("num_item_tfs") Integer numItemTfs,
            @JsonProperty("des_titulo") String desTitulo,
            @JsonProperty("nom_estado") String nomEstado,
            @JsonProperty("nom_asignado") String nomAsignado,
            @JsonProperty("nom_severidad") String nomSeveridad,
            @JsonProperty("nom_area") String nomArea,
            @JsonProperty("stp_creado") Instant stpCreado,
            @JsonProperty("ref_url") String refUrl,
            @JsonProperty("id_proyecto") Long idProyecto,
            @JsonProperty("nom_proyecto") String nomProyecto,
            @JsonProperty("cve_cuenta") String cveCuenta,
            @JsonProperty("nom_cuenta") String nomCuenta) {
    }

    public record FiltrosIncidenciaDto(
            @JsonProperty("severidades") List<String> severidades,
            @JsonProperty("estados") List<String> estados,
            @JsonProperty("asignados") List<String> asignados) {
    }

    public record SemanaDto(
            @JsonProperty("fec_semana") LocalDate fecSemana,
            @JsonProperty("por_avance_cp") BigDecimal porAvanceCp,
            @JsonProperty("num_cp_identificados") Integer numCpIdentificados,
            @JsonProperty("num_cp_disenados") Integer numCpDisenados,
            @JsonProperty("num_hallazgos_abiertos") Integer numHallazgosAbiertos,
            @JsonProperty("num_hallazgos_total") Integer numHallazgosTotal) {
    }

    public record EvaluacionDto(
            @JsonProperty("id_evaluacion") Long idEvaluacion,
            @JsonProperty("cve_pantalla") String cvePantalla,
            @JsonProperty("cve_opinion") String cveOpinion,
            @JsonProperty("des_opinion") String desOpinion,
            @JsonProperty("des_comentario") String desComentario,
            @JsonProperty("cve_cuenta") String cveCuenta,
            @JsonProperty("nom_cuenta") String nomCuenta,
            @JsonProperty("stp_alta") Instant stpAlta) {
    }
}
