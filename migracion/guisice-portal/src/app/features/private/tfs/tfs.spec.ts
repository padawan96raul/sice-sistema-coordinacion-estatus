import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { ErrorApi, Pagina } from '../../../core/api/api-tablero.service';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { ROL } from '../../../shared/constants/roles';
import { Tfs } from './tfs';
import { TfsApiService } from './tfs-api.service';
import { CapturasTfsApiService } from './componentes/capturas-tfs/capturas-tfs-api.service';
import { ItemTfs, ResumenTfs } from './tfs.model';

const resumen = (cambios: Partial<ResumenTfs> = {}): ResumenTfs => ({
    idProyecto: 3, nombreProyecto: 'Cartillas (demo)', consultaUrl: 'https://tfs.ejemplo.mx/c/p/_queries/query/1', enlaceTfs: null,
    ultimaSync: null, errorSync: null, isTfsHabilitado: true,
    conteos: [
        { cveTipo: 'hu', tipo: 'Historias de usuario', numElementos: 1, ultimaCarga: null },
        { cveTipo: 'hallazgo', tipo: 'Hallazgos', numElementos: 2, ultimaCarga: '2026-12-18T10:00:00-06:00' },
        { cveTipo: 'tarea', tipo: 'Tareas', numElementos: 0, ultimaCarga: null },
        { cveTipo: 'caso', tipo: 'Casos de prueba', numElementos: 0, ultimaCarga: null },
    ],
    ...cambios,
});

const item = (num: number, titulo: string): ItemTfs => ({
    idItem: num, cveTipo: 'hallazgo', numItem: num, titulo, tipoWorkItem: 'Bug', estado: 'Activo', asignado: 'Ana (demo)', severidad: '2 - Alta',
    prioridad: null, area: 'Afiliación', etiquetas: null, iteracion: null, creado: null, modificado: null, url: `https://tfs.ejemplo.mx/_workitems/edit/${num}`,
});

const pagina = (items: ItemTfs[]) => ({ content: items, totalElements: items.length, pageNumber: 0, last: true }) as unknown as Pagina<ItemTfs>;

describe('Tfs', () => {
    let api: jasmine.SpyObj<TfsApiService>;

    function crear(rol: string): ComponentFixture<Tfs> {
        TestBed.configureTestingModule({
            imports: [Tfs],
            providers: [
                provideRouter([]),
                { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ idProyecto: '3' }) } } },
                { provide: TfsApiService, useValue: api },
                { provide: CapturasTfsApiService, useValue: { consultar: () => of({ dashboards: [], num_max_dashboards: 5, num_max_bytes: 5242880 }), contenido: () => of() } },
                { provide: SesionService, useValue: { tieneRol: (...roles: string[]) => roles.includes(rol) } },
            ],
        });
        const f = TestBed.createComponent(Tfs);
        f.detectChanges();
        return f;
    }

    const raiz = (f: ComponentFixture<Tfs>) => f.nativeElement as HTMLElement;
    const texto = (f: ComponentFixture<Tfs>) => raiz(f).textContent ?? '';
    const boton = (f: ComponentFixture<Tfs>, etiqueta: string) =>
        Array.from(raiz(f).querySelectorAll('button')).find(b => b.textContent?.trim() === etiqueta) as HTMLButtonElement | undefined;

    beforeEach(() => {
        api = jasmine.createSpyObj<TfsApiService>('TfsApiService', ['resumen', 'elementos', 'configurar', 'sincronizar', 'importar']);
        api.resumen.and.returnValue(of(resumen()));
        api.elementos.and.returnValue(of(pagina([item(101, 'No guarda la CURP (demo)'), item(102, 'Botón sin etiqueta (demo)')])));
    });

    it('muestra los conteos por tipo y los hallazgos con su enlace a TFS', () => {
        const f = crear(ROL.OPERATIVO);
        expect(api.resumen).toHaveBeenCalledWith(3);
        expect(api.elementos).toHaveBeenCalledWith(3, 'hallazgo', 0, 50);
        expect(texto(f)).toContain('Cartillas (demo) · 3 elemento(s) cargado(s)');
        expect(texto(f)).toContain('Última carga 18/12/2026');
        expect(texto(f)).toContain('No guarda la CURP (demo)');
        expect(raiz(f).querySelector('a[aria-label="Abrir 101 en TFS"]')?.getAttribute('href')).toContain('/_workitems/edit/101');
    });

    it('el jefe ve todo en lectura: sin sincronizar, editar ni cargar', () => {
        const f = crear(ROL.JEFE);
        expect(texto(f)).toContain('No guarda la CURP (demo)');
        expect(boton(f, 'Sincronizar hallazgos')).toBeUndefined();
        expect(boton(f, 'Editar consulta')).toBeUndefined();
        expect(raiz(f).querySelector('#archivoImportar')).toBeNull();
    });

    it('no deja sincronizar sin consulta y explica por qué', () => {
        api.resumen.and.returnValue(of(resumen({ consultaUrl: null })));
        const f = crear(ROL.OPERATIVO);
        expect(boton(f, 'Sincronizar hallazgos')?.disabled).toBeTrue();
        expect(texto(f)).toContain('primero guarda la URL de la consulta');
    });

    it('con TFS apagado en el ambiente no sincroniza pero sí deja cargar archivos', () => {
        api.resumen.and.returnValue(of(resumen({ isTfsHabilitado: false })));
        const f = crear(ROL.OPERATIVO);
        expect(boton(f, 'Sincronizar hallazgos')?.disabled).toBeTrue();
        expect(texto(f)).toContain('La conexión con TFS está apagada');
        expect(raiz(f).querySelector('#archivoImportar')).toBeTruthy();
    });

    it('pinta el 502 de la sincronización y vuelve a leer el error guardado', () => {
        api.sincronizar.and.returnValue(throwError(() => new ErrorApi('TFS respondió con un error.', 502, 'ERROR_TFS')));
        const f = crear(ROL.OPERATIVO);
        api.resumen.and.returnValue(of(resumen({ errorSync: 'TFS respondió 500 (demo)' })));
        boton(f, 'Sincronizar hallazgos')!.click();
        f.detectChanges();
        expect(raiz(f).querySelector('.alert-danger')?.textContent).toContain('TFS respondió con un error.');
        expect(texto(f)).toContain('La última sincronización falló: TFS respondió 500 (demo)');
    });

    it('no carga sin archivo; al pegar texto importa, avisa y muestra el resultado', () => {
        api.importar.and.returnValue(of({
            mensaje: 'Se cargaron 2 tareas desde texto pegado.',
            resultado: { cveTipo: 'tarea', origen: 'texto pegado', numCargados: 2, numOmitidos: 1, omitidos: ['abc'], hoja: null, filaEncabezado: 1,
                columnas: [{ campo: 'tfs_id', encabezado: 'ID' }], numTareas: 2, numGruposCasos: null },
        }));
        const f = crear(ROL.OPERATIVO);

        boton(f, 'Cargar')!.click();
        f.detectChanges();
        expect(api.importar).not.toHaveBeenCalled();
        expect(texto(f)).toContain('Elige el archivo que exportaste de TFS.');

        (raiz(f).querySelector('#modo-texto') as HTMLInputElement).click();
        f.detectChanges();
        const select = raiz(f).querySelector<HTMLSelectElement>('#tipoImportar')!;
        select.value = 'tarea';
        select.dispatchEvent(new Event('change'));
        const area = raiz(f).querySelector<HTMLTextAreaElement>('#textoImportar')!;
        area.value = 'ID\tTitle\n501\tPreparar datos (demo)';
        area.dispatchEvent(new Event('input'));
        boton(f, 'Cargar')!.click();
        f.detectChanges();

        expect(api.importar).toHaveBeenCalledWith(3, 'tarea', { texto: 'ID\tTitle\n501\tPreparar datos (demo)' });
        expect(texto(f)).toContain('Se cargaron 2 tareas desde texto pegado.');
        expect(texto(f)).toContain('Sin ID numérico o repetidos: abc');
        expect(api.elementos).toHaveBeenCalledWith(3, 'tarea', 0, 50);
    });

    it('pinta el 404 de un proyecto ajeno, que el interceptor no muestra', () => {
        api.resumen.and.returnValue(throwError(() => new ErrorApi('No se encontró el proyecto.', 404, 'RESOURCE_NOT_FOUND')));
        const f = crear(ROL.OPERATIVO);
        expect(raiz(f).querySelector('.alert-danger')?.textContent).toContain('No se encontró el proyecto.');
        expect(boton(f, 'Sincronizar hallazgos')).toBeUndefined();
    });
});
