import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { CapturasTfsApiService } from './capturas-tfs-api.service';
import { CapturasTfsApi, problemaImagen } from './capturas-tfs.model';
import { CapturasTfs } from './capturas-tfs';

const vista = (cambios: Partial<CapturasTfsApi> = {}): CapturasTfsApi => ({
    imagen: { id_archivo: 7, nom_original: 'consulta.png', ref_mime: 'image/png', num_bytes: 10 },
    dashboards: [{ des_titulo: 'Avance (demo)', ref_url: 'https://tfs.ejemplo.mx/d', archivo: { id_archivo: 8, nom_original: 'd.png', ref_mime: 'image/png', num_bytes: 10 } }],
    num_max_dashboards: 5, num_max_bytes: 5242880, ...cambios,
});

describe('CapturasTfs', () => {
    let api: jasmine.SpyObj<CapturasTfsApiService>;

    function crear(editable: boolean): ComponentFixture<CapturasTfs> {
        TestBed.configureTestingModule({ imports: [CapturasTfs], providers: [{ provide: CapturasTfsApiService, useValue: api }] });
        const f = TestBed.createComponent(CapturasTfs);
        f.componentRef.setInput('idProyecto', 3);
        f.componentRef.setInput('isEditable', editable);
        f.detectChanges();
        return f;
    }

    const raiz = (f: ComponentFixture<CapturasTfs>) => f.nativeElement as HTMLElement;
    const texto = (f: ComponentFixture<CapturasTfs>) => (raiz(f).textContent ?? '').replace(/\s+/g, ' ');
    const boton = (f: ComponentFixture<CapturasTfs>, etiqueta: string) =>
        Array.from(raiz(f).querySelectorAll('button')).find(b => b.textContent?.trim() === etiqueta) as HTMLButtonElement | undefined;

    beforeEach(() => {
        api = jasmine.createSpyObj<CapturasTfsApiService>('CapturasTfsApiService', ['consultar', 'subirImagen', 'quitarImagen', 'agregarDashboard', 'quitarDashboard', 'contenido']);
        api.consultar.and.returnValue(of(vista()));
        api.contenido.and.returnValue(of({ nombre: 'c.png', datos: new Blob([new Uint8Array([137, 80, 78, 71])], { type: 'image/png' }) }));
    });

    it('el jefe ve la imagen y los dashboards con su liga, sin botones para cambiarlos', () => {
        const f = crear(false);
        expect(texto(f)).toContain('consulta.png');
        expect(texto(f)).toContain('Dashboards (1 de 5)');
        expect(raiz(f).querySelector('a[href="https://tfs.ejemplo.mx/d"]')?.textContent).toContain('Ver en TFS');
        expect(raiz(f).querySelectorAll('img').length).toBe(2);
        expect(api.contenido).toHaveBeenCalledWith(3, 7);
        expect(boton(f, 'Quitar imagen')).toBeUndefined();
        expect(raiz(f).querySelector('#capturas-titulo')).toBeNull();
    });

    it('no agrega un dashboard sin título ni con liga que no es http', () => {
        api.consultar.and.returnValue(of(vista({ dashboards: [] })));
        const f = crear(true);
        const liga = raiz(f).querySelector('#capturas-liga') as HTMLInputElement;
        liga.value = 'javascript:alert(1)';
        liga.dispatchEvent(new Event('input'));
        boton(f, 'Agregar dashboard')!.click();
        f.detectChanges();
        expect(texto(f)).toContain('Escribe el título del dashboard.');
        expect(texto(f)).toContain('La liga debe empezar con http:// o https://.');
        expect(api.agregarDashboard).not.toHaveBeenCalled();
    });

    it('quita la imagen y pinta lo que devuelve el micro', () => {
        api.quitarImagen.and.returnValue(of({ mensaje: 'Se quitó la imagen de la consulta de TFS.', vista: vista({ imagen: undefined }) }));
        const f = crear(true);
        boton(f, 'Quitar imagen')!.click();
        f.detectChanges();
        expect(texto(f)).toContain('Se quitó la imagen');
        expect(texto(f)).toContain('Sin imagen: el correo sale sin ella.');
    });

    it('con cinco dashboards ya no ofrece agregar otro', () => {
        const d = vista().dashboards[0];
        api.consultar.and.returnValue(of(vista({ dashboards: [d, d, d, d, d] })));
        const f = crear(true);
        expect(raiz(f).querySelector('#capturas-titulo')).toBeNull();
    });

    it('valida tipo y tamaño antes de subir', () => {
        expect(problemaImagen(null, 10)).toContain('Elige');
        expect(problemaImagen(new File(['x'], 'a.gif', { type: 'image/gif' }), 10)).toContain('PNG o JPEG');
        expect(problemaImagen(new File(['x'.repeat(20)], 'a.png', { type: 'image/png' }), 10)).toContain('pasa de');
        expect(problemaImagen(new File(['x'], 'a.jpg', { type: 'image/jpeg' }), 10)).toBeNull();
    });
});
