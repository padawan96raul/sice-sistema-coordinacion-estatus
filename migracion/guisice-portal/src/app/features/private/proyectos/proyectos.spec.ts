import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { provideRouter } from '@angular/router';
import { ErrorApi, Pagina } from '../../../core/api/api-tablero.service';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { ROL } from '../../../shared/constants/roles';
import { Proyecto } from './proyecto.model';
import { Proyectos } from './proyectos';
import { ProyectosApiService } from './proyectos-api.service';
import { PlantillasApiService } from '../plantillas/plantillas-api.service';

const proyecto = (id: number, pausado = false): Proyecto => ({
    idProyecto: id, nombre: `Proyecto ${id} (demo)`, cveCuenta: 'ana.demo', nombreCuenta: 'Ana (demo)', nombreDestinatario: null,
    asunto: null, cveSaludo: 'auto', intro: null, cierre: null, horaEnvio: '18:00', isPausado: pausado,
    cveAgrupacionCaso: 'area', numDestinatarios: 1, diasEnvio: ['0', '3'], destinatarios: [], integrantes: [],
});

describe('Proyectos', () => {
    let api: jasmine.SpyObj<ProyectosApiService>;
    let modal: jasmine.SpyObj<ModalDialogService>;
    let plantillas: jasmine.SpyObj<PlantillasApiService>;

    function crear(rol: string): ComponentFixture<Proyectos> {
        TestBed.configureTestingModule({
            imports: [Proyectos],
            providers: [
                provideRouter([]),
                { provide: ProyectosApiService, useValue: api },
                { provide: ModalDialogService, useValue: modal },
                { provide: PlantillasApiService, useValue: plantillas },
                { provide: SesionService, useValue: { tieneRol: (...roles: string[]) => roles.includes(rol) } },
            ],
        });
        const f = TestBed.createComponent(Proyectos);
        f.detectChanges();
        return f;
    }

    const texto = (f: ComponentFixture<Proyectos>) => (f.nativeElement as HTMLElement).textContent ?? '';
    const boton = (f: ComponentFixture<Proyectos>, etiqueta: string) =>
        Array.from((f.nativeElement as HTMLElement).querySelectorAll('button')).find(b => b.textContent?.trim() === etiqueta);

    beforeEach(() => {
        api = jasmine.createSpyObj<ProyectosApiService>('ProyectosApiService', ['listar', 'obtener', 'registrar', 'actualizar', 'cambiarPausa', 'darDeBaja', 'equipo']);
        modal = jasmine.createSpyObj<ModalDialogService>('ModalDialogService', ['showDialog']);
        plantillas = jasmine.createSpyObj<PlantillasApiService>('PlantillasApiService', ['listar']);
        plantillas.listar.and.returnValue(of([{ id_plantilla_correo: 4, nom_plantilla: 'Corta (demo)', des_asunto: 'Avance {proyecto}', cve_saludo: 'buenas_tardes', des_intro: null, des_cierre: 'Saludos.' }]));
        const pagina = { content: [proyecto(1), proyecto(2, true)], totalElements: 2, pageNumber: 0, last: true } as unknown as Pagina<Proyecto>;
        api.listar.and.returnValue(of(pagina));
        api.equipo.and.returnValue(of([{ nombre: 'Beto (demo)', correo: 'beto.demo@ejemplo.mx' }, { nombre: 'Caro (demo)', correo: 'caro.demo@ejemplo.mx' }]));
    });

    it('el operativo ve sus proyectos, el estado y las acciones', () => {
        const f = crear(ROL.OPERATIVO);
        expect(texto(f)).toContain('Proyecto 1 (demo)');
        expect(texto(f)).toContain('En pausa');
        expect(texto(f)).toContain('1 en pausa');
        expect(boton(f, 'Nuevo proyecto')).toBeTruthy();
        expect(boton(f, 'Reanudar')).toBeTruthy();
        expect(texto(f)).not.toContain('Responsable');
    });

    it('el jefe ve la columna de responsable y ninguna accion de escritura', () => {
        const f = crear(ROL.JEFE);
        expect(texto(f)).toContain('Responsable');
        expect(boton(f, 'Nuevo proyecto')).toBeUndefined();
        expect(boton(f, 'Editar')).toBeUndefined();
        expect(boton(f, 'Dar de baja')).toBeUndefined();
        // El jefe sí llega a los datos de TFS, en lectura.
        expect((f.nativeElement as HTMLElement).querySelector('a[aria-label^="Datos de TFS"]')?.getAttribute('href')).toContain('/privado/proyectos/');
    });

    it('no manda el alta sin nombre y pide un destinatario valido', () => {
        const f = crear(ROL.OPERATIVO);
        boton(f, 'Nuevo proyecto')!.click();
        f.detectChanges();
        boton(f, 'Guardar')!.click();
        f.detectChanges();
        expect(api.registrar).not.toHaveBeenCalled();
        expect(texto(f)).toContain('Escribe el nombre del proyecto.');
        expect(texto(f)).toContain('Escribe un correo válido.');
    });

    it('registra, avisa y recarga la lista', () => {
        api.registrar.and.returnValue(of(proyecto(3)));
        const f = crear(ROL.OPERATIVO);
        boton(f, 'Nuevo proyecto')!.click();
        f.detectChanges();
        const raiz = f.nativeElement as HTMLElement;
        const escribir = (sel: string, valor: string) => {
            const el = raiz.querySelector<HTMLInputElement>(sel)!;
            el.value = valor;
            el.dispatchEvent(new Event('input'));
        };
        escribir('#nombre', 'Proyecto 3 (demo)');
        escribir('#correo-0', 'lider.demo@ejemplo.mx');
        boton(f, 'Guardar')!.click();
        f.detectChanges();

        expect(api.registrar).toHaveBeenCalledTimes(1);
        const solicitud = api.registrar.calls.mostRecent().args[0];
        expect(solicitud.nombre).toBe('Proyecto 3 (demo)');
        expect(solicitud.horaEnvio).toBe('18:00');
        expect(solicitud.destinatarios[0]).toEqual(jasmine.objectContaining({ tipo: 'para', correo: 'lider.demo@ejemplo.mx' }));
        // Jueves por omisión y todo el equipo en copia de entrada, como la 4.13.
        expect(solicitud.diasEnvio).toEqual(['3']);
        expect(solicitud.integrantes.map(i => i.correo)).toEqual(['beto.demo@ejemplo.mx', 'caro.demo@ejemplo.mx']);
        expect(texto(f)).toContain('Se registró «Proyecto 3 (demo)».');
        expect(api.listar).toHaveBeenCalledTimes(2);
        expect(raiz.querySelector('form')).toBeNull();
    });

    it('la baja pide confirmacion antes de llamar al micro', () => {
        api.darDeBaja.and.returnValue(of('Eliminación exitosa.'));
        const f = crear(ROL.OPERATIVO);
        boton(f, 'Dar de baja')!.click();
        expect(api.darDeBaja).not.toHaveBeenCalled();
        const responder = modal.showDialog.calls.mostRecent().args[1]!;
        responder(false);
        expect(api.darDeBaja).not.toHaveBeenCalled();
        responder(true);
        f.detectChanges();
        expect(api.darDeBaja).toHaveBeenCalledWith(1);
        expect(texto(f)).toContain('se dio de baja');
    });

    it('pinta el 404 del back, que el interceptor no muestra', () => {
        api.cambiarPausa.and.returnValue(throwError(() => new ErrorApi('No existe el proyecto 1.', 404, 'RESOURCE_NOT_FOUND')));
        const f = crear(ROL.OPERATIVO);
        boton(f, 'Pausar')!.click();
        f.detectChanges();
        expect(texto(f)).toContain('No existe el proyecto 1.');
    });

    it('no duplica un 400: ese lo muestra el interceptor', () => {
        api.cambiarPausa.and.returnValue(throwError(() => new ErrorApi('Datos inválidos.', 400, 'INVALID_REQUEST')));
        const f = crear(ROL.OPERATIVO);
        boton(f, 'Pausar')!.click();
        f.detectChanges();
        expect(texto(f)).not.toContain('Datos inválidos.');
    });

    it('la tabla muestra los días y la hora del envío semanal', () => {
        const f = crear(ROL.OPERATIVO);
        expect(texto(f)).toContain('Lun, Jue · 18:00');
    });

    it('guarda los días marcados y solo el equipo que quedó en copia', () => {
        api.registrar.and.returnValue(of(proyecto(3)));
        const f = crear(ROL.OPERATIVO);
        boton(f, 'Nuevo proyecto')!.click();
        f.detectChanges();
        const raiz = f.nativeElement as HTMLElement;
        const marcar = (sel: string) => raiz.querySelector<HTMLInputElement>(sel)!.click();
        marcar('#dia-3');
        marcar('#dia-0');
        marcar('#dia-4');
        marcar('#copia-0');
        const escribir = (sel: string, valor: string) => {
            const el = raiz.querySelector<HTMLInputElement>(sel)!;
            el.value = valor;
            el.dispatchEvent(new Event('input'));
        };
        escribir('#nombre', 'Proyecto 3 (demo)');
        escribir('#correo-0', 'lider.demo@ejemplo.mx');
        boton(f, 'Guardar')!.click();
        const solicitud = api.registrar.calls.mostRecent().args[0];
        expect(solicitud.diasEnvio).toEqual(['0', '4']);
        expect(solicitud.integrantes.map(i => i.correo)).toEqual(['caro.demo@ejemplo.mx']);
    });

    it('sin días no guarda y explica que se pausa en su lugar', () => {
        const f = crear(ROL.OPERATIVO);
        boton(f, 'Nuevo proyecto')!.click();
        f.detectChanges();
        const raiz = f.nativeElement as HTMLElement;
        raiz.querySelector<HTMLInputElement>('#dia-3')!.click();
        const el = raiz.querySelector<HTMLInputElement>('#nombre')!;
        el.value = 'Proyecto (demo)';
        el.dispatchEvent(new Event('input'));
        const c = raiz.querySelector<HTMLInputElement>('#correo-0')!;
        c.value = 'lider.demo@ejemplo.mx';
        c.dispatchEvent(new Event('input'));
        boton(f, 'Guardar')!.click();
        f.detectChanges();
        expect(api.registrar).not.toHaveBeenCalled();
        expect(texto(f)).toContain('Elige al menos un día');
    });

    it('un proyecto nuevo trae los textos de la 4.13 y una plantilla los reemplaza sin borrar lo que no trae', () => {
        const f = crear(ROL.OPERATIVO);
        boton(f, 'Nuevo proyecto')!.click();
        f.detectChanges();
        const raiz = f.nativeElement as HTMLElement;
        expect(raiz.querySelector<HTMLInputElement>('#asunto')!.value).toBe('Estatus del proyecto {proyecto} - Semana {semana}');
        const intro = raiz.querySelector<HTMLTextAreaElement>('#intro')!.value;
        boton(f, 'Aplicar')!.click();
        f.detectChanges();
        expect(raiz.querySelector<HTMLInputElement>('#asunto')!.value).toBe('Avance {proyecto}');
        expect(raiz.querySelector<HTMLSelectElement>('#cveSaludo')!.value).toBe('buenas_tardes');
        expect(raiz.querySelector<HTMLTextAreaElement>('#intro')!.value).toBe(intro);
        expect(raiz.querySelector<HTMLTextAreaElement>('#cierre')!.value).toBe('Saludos.');
        expect(texto(f)).toContain('{semana}');
    });
});
