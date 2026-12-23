import { adaptarSesionJwt } from './adaptador-sesion';
import { TokenResponse } from './autenticacion.service';
import { ElfEncryptedStorage } from '../state-manager/elf/elf-encrypted-storage';

describe('Adaptación de sesión y recuperación de almacenamiento', () => {
  const response = (payload: object): TokenResponse => ({ accessToken: 'e30.' + btoa(JSON.stringify(payload)).replace(/=+$/, '') + '.firma', refreshToken: null, expiresIn: 300, tokenType: 'Bearer', primerAcceso: false });
  it('normaliza los claims sin conservar un refresh inexistente', () => {
    const sesion = adaptarSesionJwt(response({ exp: Date.now() / 1000 + 300, sub: '0001', roles: ['ROLE_LECTURA'] }));
    expect(sesion.usuario?.matricula).toBe('0001'); expect(sesion.refresh_token).toBeUndefined(); expect(sesion.usuario?.roles).toEqual(['ROLE_LECTURA']);
  });
  it('rechaza vigencia ausente o vencida antes de guardar el token', () => {
    expect(() => adaptarSesionJwt(response({ sub: '0001' }))).toThrow();
    expect(() => adaptarSesionJwt(response({ exp: Date.now() / 1000 - 1 }))).toThrow();
  });
  it('un valor persistido dañado no impide inicializar el portal ni borra otras claves', async () => {
    const storage = new ElfEncryptedStorage(); sessionStorage.setItem('prueba-corrupta', 'contenido dañado'); sessionStorage.setItem('prueba-ajena', 'conservar');
    try {
      expect(await storage.getItem('prueba-corrupta')).toBeNull(); expect(sessionStorage.getItem('prueba-corrupta')).toBeNull(); expect(sessionStorage.getItem('prueba-ajena')).toBe('conservar');
    } finally { sessionStorage.removeItem('prueba-corrupta'); sessionStorage.removeItem('prueba-ajena'); }
  });
});
