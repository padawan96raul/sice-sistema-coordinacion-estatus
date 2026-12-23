package mx.gob.imss.mssice.equipo.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Opinión sobre una pantalla. La cuenta sale del token, nunca del cuerpo. */
public record SolicitudEvaluacionDto(
        @JsonProperty("cve_pantalla") @NotBlank @Size(max = 60) @Pattern(regexp = "^[a-z0-9_-]+$") String cvePantalla,
        @JsonProperty("cve_opinion") @NotBlank @Size(max = 20) String cveOpinion,
        @JsonProperty("des_comentario") @Size(max = 1000) String desComentario) {
}
