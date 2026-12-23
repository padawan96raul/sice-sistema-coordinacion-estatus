import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { FrasesApiService } from './frases-api.service';
import { Frases } from './frases';
import { FrasesApi } from './frases.model';

const GUARDADAS: FrasesApi = { tarea: ['UX (demo)'], observacion: ['Sin bloqueos'], nota: [], ind_editable: true, ind_predeterminadas: false };

describe('Frases', () => {
    let api: jasmine.SpyObj<FrasesApiService>;

    function crear(frases: FrasesApi = GUARDADAS): ComponentFixture<Frases> {
        api.consultar.and.returnValue(of(frases));
        TestBed.configureTestingModule({ imports: [Frases], providers: [{ provide: FrasesApiService, useValue: api }] });
        const f = TestBed.createComponent(Frases);
        f.detectChanges();
        return f;
    }

    const raiz = (f: ComponentFixture<Frases>) => f.nativeElement as HTMLElement;
    const texto = (f: ComponentFixture<Frases>) => (raiz(f).textContent ?? '').replace(/\s+/g, ' ');
    const boton = (f: ComponentFixture<Frases>, etiqueta: string) =>
        Array.from(raiz(f).querySelectorAll('button')).find(b => b.textContent?.trim() === etiqueta) as HTMLButtonElement;
    const escribir = (f: ComponentFixture<Frases>, id: string, valor: string) => {
        const t = raiz(f).querySelector(`#${id}`) as HTMLTextAreaElement;
        t.value = valor;
        t.dispatchEvent(new Event('input'));
        f.detectChanges();
    };

    beforeEach(() => {
        api = jasmine.createSpyObj<FrasesApiService>('FrasesApiService', ['consultar', 'guardar']);
    });

    it('pinta una frase por renglón y no deja guardar sin cambios', () => {
        const f = crear();
        expect((raiz(f).querySelector('#frases-tarea') as HTMLTextAreaElement).value).toBe('UX (demo)');
        expect(texto(f)).toContain('Tareas (1)');
        expect(texto(f)).not.toContain('versión 4.13');
        expect(boton(f, 'Guardar frases').disabled).toBeTrue();
    });

    it('avisa cuando son las de la 4.13', () => {
        expect(texto(crear({ ...GUARDADAS, ind_predeterminadas: true }))).toContain('estas son las de siempre de la versión 4.13');
    });

    it('guarda las listas sin renglones vacíos ni espacios y muestra el mensaje del micro', () => {
        api.guardar.and.returnValue(of({ mensaje: 'Frases guardadas.', frases: { ...GUARDADAS, nota: ['Nota (demo)'] } }));
        const f = crear();
        escribir(f, 'frases-nota', '  Nota (demo)  \n\n');
        expect(texto(f)).toContain('Nota (1)');
        boton(f, 'Guardar frases').click();
        f.detectChanges();
        expect(api.guardar).toHaveBeenCalledWith({ tarea: ['UX (demo)'], observacion: ['Sin bloqueos'], nota: ['Nota (demo)'] });
        expect(texto(f)).toContain('Frases guardadas.');
        expect(boton(f, 'Guardar frases').disabled).toBeTrue();
    });

    it('una frase de más de 1000 caracteres no deja guardar y dice cuál', () => {
        const f = crear();
        escribir(f, 'frases-observacion', 'Sin bloqueos\n' + 'x'.repeat(1001));
        expect(texto(f)).toContain('Observaciones, frase 2: admite hasta 1000 caracteres.');
        expect(boton(f, 'Guardar frases').disabled).toBeTrue();
        boton(f, 'Descartar cambios').click();
        f.detectChanges();
        expect((raiz(f).querySelector('#frases-observacion') as HTMLTextAreaElement).value).toBe('Sin bloqueos');
    });
});
