/**
 * Claves de catalogo que el front necesita nombrar.
 *
 * ESQUELETO: vacio a proposito. Un catalogo se consume del micro de catalogos, no se escribe
 * aqui. Esto es solo para las pocas claves que el front tiene que reconocer por nombre, por
 * ejemplo un estatus que cambia el color de una fila.
 *
 * Las claves de catalogo son TEXTO, nunca numero: una clave como `01000000010000` pierde los
 * ceros iniciales en cuanto alguien la convierte a entero.
 */
export const CATALOGO = {} as const;
