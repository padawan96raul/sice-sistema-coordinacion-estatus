import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { CopiaJefeApiService } from './copia-jefe-api.service';
import { CopiaJefeApi, problemaCopia } from './copia-jefe.model';
import { CopiaJefeTarjeta } from './copia-jefe';

const vista = (cambios: Partial<CopiaJefeApi> = {}): CopiaJefeApi => ({
    ind_activa: true, destinatarios: ['Jefa (demo) <jefa.demo@ejemplo.mx>'], avisos: [], ...cambios,
});

describe('CopiaJefeTarjeta', () => {
    let api: jasmine.SpyObj<CopiaJefeApiService>;

    function crear(): ComponentFixture<CopiaJefeTarjeta> {
        TestBed.configureTestingModule({ imports: [CopiaJefeTarjeta], providers: [{ provide: CopiaJefeApiService, useValue: api }] });
        const f = TestBed.createComponent(CopiaJefeTarjeta);
        f.detectChanges();
        return f;
    }

    const raiz = (f: ComponentFixture<CopiaJefeTarjeta>) => f.nativeElement as HTMLElement;
    const texto = (f: ComponentFixture<CopiaJefeTarjeta>) => (raiz(f).textContent ?? '').replace(/\s+/g, ' ');
    const boton = (f: ComponentFixture<CopiaJefeTarjeta>, etiqueta: string) =>
        Array.from(raiz(f).querySelectorAll('button')).find(b => b.textContent?.trim() === etiqueta) as HTMLButtonElement | undefined;
    const escribir = (f: ComponentFixture<CopiaJefeTarjeta>, valor: string) => {
        const input = raiz(f).querySelector('#copia-jefe-para') as HTMLInputElement;
        input.value = valor;
        input.dispatchEvent(new Event('input'));
        f.detectChanges();
    };

    beforeEach(() => {
        api = jasmine.createSpyObj<CopiaJefeApiService>('CopiaJefeApiService', ['consultar', 'guardar']);
        api.consultar.and.returnValue(of(vista()));
    });

    it('sin lista escrita dice que van los jefes con correo en su cuenta', () => {
        const f = crear();
        expect(texto(f)).toContain('Cada correo de estatus lleva en CC a Jefa (demo) <jefa.demo@ejemplo.mx>');
        expect(texto(f)).toContain('los jefes con correo en su cuenta');
    });

    it('apagada lo dice y muestra los avisos del micro', () => {
        api.consultar.and.returnValue(of(vista({ ind_activa: false, avisos: ['La copia está apagada: los correos de estatus salen sin el jefe en CC.'] })));
        const f = crear();
        expect(texto(f)).toContain('Apagada:');
        expect(raiz(f).querySelector('.copia-jefe-alerta')?.textContent).toContain('La copia está apagada');
    });

    it('no deja guardar un correo inválido y guarda apagada con la lista', () => {
        api.guardar.and.returnValue(of({ mensaje: 'Se guardó la copia al jefe de área.', vista: vista({ ind_activa: false, ref_para: 'sub.demo@ejemplo.mx' }) }));
        const f = crear();
        boton(f, 'Cambiar')!.click();
        f.detectChanges();
        escribir(f, 'sub.demo@ejemplo.mx, no-es-correo');
        expect(boton(f, 'Guardar')!.disabled).toBeTrue();
        expect(texto(f)).toContain('No son correos válidos: no-es-correo.');
        escribir(f, ' sub.demo@ejemplo.mx ');
        const check = raiz(f).querySelector('#copia-jefe-activa') as HTMLInputElement;
        check.checked = false;
        check.dispatchEvent(new Event('change'));
        f.detectChanges();
        boton(f, 'Guardar')!.click();
        f.detectChanges();
        expect(api.guardar).toHaveBeenCalledOnceWith(false, 'sub.demo@ejemplo.mx');
        expect(texto(f)).toContain('Se guardó la copia al jefe de área.');
        expect(texto(f)).toContain('Apagada:');
        expect(raiz(f).querySelector('form')).toBeNull();
    });

    it('si falla al guardar se queda el formulario (el interceptor muestra el error)', () => {
        api.guardar.and.returnValue(throwError(() => new Error('400')));
        const f = crear();
        boton(f, 'Cambiar')!.click();
        f.detectChanges();
        boton(f, 'Guardar')!.click();
        f.detectChanges();
        expect(api.guardar).toHaveBeenCalledOnceWith(true, '');
        expect(raiz(f).querySelector('form')).not.toBeNull();
        expect(boton(f, 'Guardar')!.disabled).toBeFalse();
    });

    it('problemaCopia acepta vacío y separa por coma, punto y coma o espacio', () => {
        expect(problemaCopia('')).toBeNull();
        expect(problemaCopia('A.Demo@Ejemplo.mx; b.demo@ejemplo.mx c.demo@ejemplo.mx')).toBeNull();
        expect(problemaCopia(Array.from({ length: 21 }, (_, i) => `p${i}.demo@ejemplo.mx`).join(','))).toContain('20 destinatarios');
    });
});
