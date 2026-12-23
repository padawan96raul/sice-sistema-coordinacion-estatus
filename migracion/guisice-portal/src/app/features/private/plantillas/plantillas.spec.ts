import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { Plantillas } from './plantillas';
import { PlantillasApiService } from './plantillas-api.service';

describe('Plantillas', () => {
    let api: jasmine.SpyObj<PlantillasApiService>;
    let modal: jasmine.SpyObj<ModalDialogService>;

    function crear(): ComponentFixture<Plantillas> {
        TestBed.configureTestingModule({
            imports: [Plantillas],
            providers: [{ provide: PlantillasApiService, useValue: api }, { provide: ModalDialogService, useValue: modal }],
        });
        const f = TestBed.createComponent(Plantillas);
        f.detectChanges();
        return f;
    }
    const raiz = (f: ComponentFixture<Plantillas>) => f.nativeElement as HTMLElement;
    const boton = (f: ComponentFixture<Plantillas>, t: string) => Array.from(raiz(f).querySelectorAll('button')).find(b => b.textContent?.trim() === t);
    const escribir = (f: ComponentFixture<Plantillas>, sel: string, v: string) => {
        const el = raiz(f).querySelector<HTMLInputElement>(sel)!;
        el.value = v;
        el.dispatchEvent(new Event('input'));
    };

    beforeEach(() => {
        api = jasmine.createSpyObj<PlantillasApiService>('PlantillasApiService', ['listar', 'guardar', 'darDeBaja']);
        modal = jasmine.createSpyObj<ModalDialogService>('ModalDialogService', ['showDialog']);
        api.listar.and.returnValue(of([{ id_plantilla_correo: 1, nom_plantilla: 'Semanal (demo)', des_asunto: 'Estatus {proyecto}', cve_saludo: null, des_intro: 'Hola', des_cierre: null }]));
    });

    it('lista las plantillas con su asunto y el saludo que dejan', () => {
        const f = crear();
        expect(raiz(f).textContent).toContain('Semanal (demo)');
        expect(raiz(f).textContent).toContain('Estatus {proyecto}');
        expect(raiz(f).textContent).toContain('El del proyecto');
    });

    it('una nueva trae los textos de la 4.13 y se guarda con el nombre', () => {
        api.guardar.and.returnValue(of('Registro exitoso.'));
        const f = crear();
        boton(f, 'Nueva plantilla')!.click();
        f.detectChanges();
        escribir(f, '#nombrePlantilla', 'Corta (demo)');
        boton(f, 'Guardar')!.click();
        f.detectChanges();
        const enviada = api.guardar.calls.mostRecent().args[0];
        expect(enviada.nom_plantilla).toBe('Corta (demo)');
        expect(enviada.des_asunto).toContain('{proyecto}');
        expect(enviada.id_plantilla_correo).toBeUndefined();
        expect(raiz(f).textContent).toContain('Se guardó la plantilla «Corta (demo)».');
    });

    it('sin nombre o sin textos no guarda', () => {
        const f = crear();
        boton(f, 'Nueva plantilla')!.click();
        f.detectChanges();
        escribir(f, '#asuntoPlantilla', '');
        escribir(f, '#introPlantilla', '');
        escribir(f, '#cierrePlantilla', '');
        boton(f, 'Guardar')!.click();
        f.detectChanges();
        expect(api.guardar).not.toHaveBeenCalled();
        expect(raiz(f).textContent).toContain('Escribe el nombre de la plantilla.');
        expect(raiz(f).textContent).toContain('al menos el asunto');
    });

    it('muestra el 409 de nombre repetido, que el interceptor no pinta', () => {
        api.guardar.and.returnValue(throwError(() => new ErrorApi('Ya hay una plantilla con el nombre «Semanal (demo)».', 409, 'PLANTILLA_REPETIDA')));
        const f = crear();
        boton(f, 'Editar')!.click();
        f.detectChanges();
        boton(f, 'Guardar')!.click();
        f.detectChanges();
        expect(api.guardar.calls.mostRecent().args[0].id_plantilla_correo).toBe(1);
        expect(raiz(f).textContent).toContain('Ya hay una plantilla');
    });

    it('quitar pide confirmación', () => {
        api.darDeBaja.and.returnValue(of('Eliminación exitosa.'));
        const f = crear();
        boton(f, 'Quitar')!.click();
        expect(api.darDeBaja).not.toHaveBeenCalled();
        modal.showDialog.calls.mostRecent().args[1]!(true);
        expect(api.darDeBaja).toHaveBeenCalledWith(1);
    });
});
