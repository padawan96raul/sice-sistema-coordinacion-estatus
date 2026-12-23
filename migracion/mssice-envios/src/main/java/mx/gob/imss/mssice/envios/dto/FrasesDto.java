package mx.gob.imss.mssice.envios.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Frases sugeridas (frases de la 4.13), una lista por tipo de sicec_tipo_frase. Al guardar, una lista nula no se toca.
 * {@code ind_editable} (solo el jefe) e {@code ind_predeterminadas} (nadie ha guardado frases: son las de la 4.13) solo salen.
 * Una frase puede llevar {@code \\n} para un salto de línea y los marcadores del correo, como en la 4.13.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FrasesDto(
        @JsonProperty("tarea") List<String> tarea,
        @JsonProperty("observacion") List<String> observacion,
        @JsonProperty("nota") List<String> nota,
        @JsonProperty("ind_editable") Boolean indEditable,
        @JsonProperty("ind_predeterminadas") Boolean indPredeterminadas) {
}
