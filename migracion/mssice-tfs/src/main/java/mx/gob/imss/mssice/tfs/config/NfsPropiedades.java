package mx.gob.imss.mssice.tfs.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Carpeta del NFS donde viven las capturas de TFS (R-11, como GPIA): {@code NFS_RUTA/SICE/<NFS_AMBIENTE>/<tipo>/}.
 * En OpenShift es el volumen montado en el pod; en la PC, una carpeta local. Sin valores por omisión.
 */
@ConfigurationProperties("app.nfs")
public record NfsPropiedades(String ruta, String ambiente) {
}
