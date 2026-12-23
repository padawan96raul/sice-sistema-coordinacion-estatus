package mx.gob.imss.mssice.envios.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Carpeta del NFS (el mismo volumen que mssice-tfs): de ahí se leen las capturas del anexo. Sin valor por omisión. */
@ConfigurationProperties("app.nfs")
public record NfsPropiedades(String ruta) {
}
