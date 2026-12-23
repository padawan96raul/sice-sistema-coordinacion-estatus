import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { ErrorApi } from '../../../../../core/api/api-tablero.service';
import { TfsApiService } from '../../../tfs/tfs-api.service';
import { SincronizacionTfs } from '../../../tfs/tfs.model';
import { SincronizacionTfsTarjeta } from './sincronizacion-tfs';

const vista = (cambios: Partial<SincronizacionTfs> = {}): SincronizacionTfs => ({
    num_minutos: 60, ind_configurado: false, ind_programador: true, ind_tfs_habilitado: true, num_minutos_omision: 60, num_minutos_maximo: 1440,
    ...cambios,
});

describe('SincronizacionTfsTarjeta', () => {
    let api: jasmine.SpyObj<TfsApiService>;

    function crear(): ComponentFixture<SincronizacionTfsTarjeta> {
        TestBed.configureTestingModule({ imports: [SincronizacionTfsTarjeta], providers: [{ provide: TfsApiService, useValue: api }] });
        const f = TestBed.createComponent(SincronizacionTfsTarjeta);
        f.detectChanges();
        return f;
    }

    const raiz = (f: ComponentFixture<SincronizacionTfsTarjeta>) => f.nativeElement as HTMLElement;
    const texto = (f: ComponentFixture<SincronizacionTfsTarjeta>) => (raiz(f).textContent ?? '').replace(/\s+/g, ' ');
    const boton = (f: ComponentFixture<SincronizacionTfsTarjeta>, etiqueta: string) =>
        Array.from(raiz(f).querySelectorAll('button')).find(b => b.textContent?.trim() === etiqueta) as HTMLButtonElement | undefined;
    const escribir = (f: ComponentFixture<SincronizacionTfsTarjeta>, valor: string) => {
        const input = raiz(f).querySelector('#sync-tfs-minutos') as HTMLInputElement;
        input.value = valor;
        input.dispatchEvent(new Event('input'));
        f.detectChanges();
    };

    beforeEach(() => {
        api = jasmine.createSpyObj<TfsApiService>('TfsApiService', ['sincronizacionAutomatica', 'guardarSincronizacionAutomatica']);
        api.sincronizacionAutomatica.and.returnValue(of(vista()));
    });

    it('muestra el periodo por omisión y que también sincroniza antes del envío', () => {
        const f = crear();
        expect(texto(f)).toContain('Cada 60 minutos (valor por omisión).');
        expect(texto(f)).toContain('15 minutos previos a su envío');
        expect(raiz(f).querySelector('.sync-tfs-alerta')).toBeNull();
    });

    it('avisa cuando el programador o la conexión con TFS están apagados en el ambiente', () => {
        api.sincronizacionAutomatica.and.returnValue(of(vista({ ind_programador: false, num_minutos: 0, ind_configurado: true })));
        const f = crear();
        expect(texto(f)).toContain('Solo antes de cada envío');
        expect(texto(f)).not.toContain('valor por omisión');
        expect(texto(f)).toContain('El programador está apagado');
        TestBed.resetTestingModule();
        api.sincronizacionAutomatica.and.returnValue(of(vista({ ind_tfs_habilitado: false, ind_programador: false })));
        expect(texto(crear())).toContain('La conexión con TFS está apagada');
    });

    it('no deja guardar fuera de 0 a 1440 ni con decimales, y guarda el número con el mensaje del micro', () => {
        api.guardarSincronizacionAutomatica.and.returnValue(of({ mensaje: 'Guardado. Los proyectos se sincronizan con TFS cada 15 minutos.',
            vista: vista({ num_minutos: 15, ind_configurado: true }) }));
        const f = crear();
        boton(f, 'Cambiar')!.click();
        f.detectChanges();
        expect((raiz(f).querySelector('#sync-tfs-minutos') as HTMLInputElement).value).toBe('60');
        for (const malo of ['1441', '-1', '2.5', '']) {
            escribir(f, malo);
            expect(boton(f, 'Guardar')!.disabled).withContext(malo).toBeTrue();
            expect(raiz(f).querySelector('[role="alert"]')).withContext(malo).not.toBeNull();
        }
        escribir(f, '15');
        expect(boton(f, 'Guardar')!.disabled).toBeFalse();
        boton(f, 'Guardar')!.click();
        f.detectChanges();
        expect(api.guardarSincronizacionAutomatica).toHaveBeenCalledOnceWith(15);
        expect(texto(f)).toContain('Guardado. Los proyectos se sincronizan con TFS cada 15 minutos.');
        expect(texto(f)).toContain('Cada 15 minutos.');
        expect(raiz(f).querySelector('form')).toBeNull();
    });

    it('si el micro rechaza, el formulario sigue abierto para corregir (el interceptor muestra el error)', () => {
        api.guardarSincronizacionAutomatica.and.returnValue(throwError(() => new ErrorApi('Los minutos deben ser…', 400, 'MINUTOS_INVALIDOS', 'negocio')));
        const f = crear();
        boton(f, 'Cambiar')!.click();
        f.detectChanges();
        escribir(f, '0');
        boton(f, 'Guardar')!.click();
        f.detectChanges();
        expect(raiz(f).querySelector('form')).not.toBeNull();
        expect(boton(f, 'Guardar')!.disabled).toBeFalse();
    });
});
