package mx.gob.imss.mssice.envios.service.implement;

import java.util.List;
import mx.gob.imss.mssice.envios.correo.CorreoArmado;
import mx.gob.imss.mssice.envios.correo.DatosCorreo;
import mx.gob.imss.mssice.envios.correo.Direccion;
import mx.gob.imss.mssice.envios.projection.ProyectoCorreoProjection;

/** El correo de un proyecto, armado y con sus destinatarios, antes de decidir por dónde sale. */
record CorreoPreparado(
        ProyectoCorreoProjection proyecto,
        DatosCorreo datos,
        CorreoArmado correo,
        List<Direccion> para,
        List<Direccion> cc,
        /** La cuenta dueña: remitente del .eml y destino de «Prueba a mí»; null si no tiene correo. */
        Direccion persona,
        String huella,
        boolean sinCambios,
        List<String> avisos) {
}
