import { formatearFechaApi, formatearFechaCorta } from './date.utils';

describe('Fechas del portal', () => {
  it('conserva día, mes y año al quitar únicamente los puntos de abreviación', () => {
    const fecha = formatearFechaCorta('2026-10-18T12:00:00Z');
    expect(fecha).toContain('18'); expect(fecha).toContain('oct'); expect(fecha).toContain('2026'); expect(fecha).not.toContain('.');
  });
  it('conserva el formato de calendario para filtros y admite ausencia de fecha visible', () => {
    expect(formatearFechaApi(new Date(2026, 0, 3))).toBe('2026-01-03'); expect(formatearFechaCorta(null)).toBe('');
  });
});
