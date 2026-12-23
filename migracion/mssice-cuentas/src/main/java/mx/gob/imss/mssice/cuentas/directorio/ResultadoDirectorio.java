package mx.gob.imss.mssice.cuentas.directorio;

/** Lo que responde el Directorio Activo al intentar entrar con usuario y contrasena. */
public enum ResultadoDirectorio {
    /** Usuario y contrasena correctos. */
    VALIDO,
    /** Usuario o contrasena incorrectos, o cuenta deshabilitada: no se distingue a proposito. */
    INVALIDO,
    /** La cuenta de red esta bloqueada por intentos fallidos (codigo 775 de AD). */
    BLOQUEADO,
    /** La contrasena de red vencio o se debe cambiar (codigos 532 y 773 de AD). */
    CONTRASENA_VENCIDA
}
