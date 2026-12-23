import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { ErrorApi, Pagina } from '../../../core/api/api-tablero.service';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { ROL } from '../../../shared/constants/roles';
import { Correo } from './correo';
import { CorreoApiService } from './correo-api.service';
import { Envio, VistaCorreo } from './correo.model';

const vista = (cambios: Partial<VistaCorreo> = {}): VistaCorreo => ({
    idProyecto: 3, nombreProyecto: 'Cartillas (demo)', asunto: 'Estatus semanal (demo)', para: ['lider.demo@ejemplo.mx'],
    cc: ['jefa.demo@ejemplo.mx'], html: '<p style="color:#611232">Hola (demo)</p>', texto: 'Hola (demo)', isSinCambios: false,
    isSmtpHabilitado: false, avisos: ['Tu cuenta no tiene firma.'], ...cambios,
});

const envio: Envio = {
    idEnvio: 1, nombreProyecto: 'Cartillas (demo)', disparo: 'Manual', cveEstado: 'borrador', estado: 'Borrador',
    destinatarios: 'lider.demo@ejemplo.mx | CC: jefa.demo@ejemplo.mx', asunto: 'Estatus semanal (demo)', detalle: null,
    isSinCambios: false, fecha: '2026-12-21T15:00:00Z', usuario: 'ana.demo',
};

const pagina = (items: Envio[]) => ({ content: items, totalElements: items.length, pageNumber: 0, last: true }) as unknown as Pagina<Envio>;

describe('Correo', () => {
    let api: jasmine.SpyObj<CorreoApiService>;
    let modal: jasmine.SpyObj<ModalDialogService>;

    function crear(rol: string): ComponentFixture<Correo> {
        TestBed.configureTestingModule({
            imports: [Correo],
            providers: [
                provideRouter([]),
                { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ idProyecto: '3' }) } } },
                { provide: CorreoApiService, useValue: api },
                { provide: ModalDialogService, useValue: modal },
                { provide: SesionService, useValue: { tieneRol: (...roles: string[]) => roles.includes(rol) } },
            ],
        });
        const f = TestBed.createComponent(Correo);
        f.detectChanges();
        return f;
    }

    const raiz = (f: ComponentFixture<Correo>) => f.nativeElement as HTMLElement;
    const texto = (f: ComponentFixture<Correo>) => raiz(f).textContent ?? '';
    const boton = (f: ComponentFixture<Correo>, etiqueta: string) =>
        Array.from(raiz(f).querySelectorAll('button')).find(b => b.textContent?.trim() === etiqueta) as HTMLButtonElement | undefined;

    beforeEach(() => {
        api = jasmine.createSpyObj<CorreoApiService>('CorreoApiService', ['vistaPrevia', 'descargarEml', 'enviar', 'historial']);
        modal = jasmine.createSpyObj<ModalDialogService>('ModalDialogService', ['showDialog']);
        api.vistaPrevia.and.returnValue(of(vista()));
        api.historial.and.returnValue(of(pagina([envio])));
    });

    it('muestra encabezado, avisos, la vista previa en un iframe sin permisos y el historial', () => {
        const f = crear(ROL.OPERATIVO);
        expect(api.vistaPrevia).toHaveBeenCalledWith(3);
        expect(api.historial).toHaveBeenCalledWith(3, 0, 20);
        expect(texto(f)).toContain('lider.demo@ejemplo.mx');
        expect(texto(f)).toContain('Tu cuenta no tiene firma.');
        const marco = raiz(f).querySelector('iframe') as HTMLIFrameElement;
        expect(marco.getAttribute('sandbox')).toBe('');
        // Los estilos en línea del correo llegan al iframe: el sanitizador no los quitó.
        expect(marco.getAttribute('srcdoc')).toContain('style="color:#611232"');
        expect(texto(f)).toContain('Borrador');
    });

    it('con el relay apagado solo deja descargar el .eml y lo explica', () => {
        const f = crear(ROL.OPERATIVO);
        expect(boton(f, 'Descargar para Outlook (.eml)')?.disabled).toBeFalse();
        expect(boton(f, 'Enviar desde SICE')?.disabled).toBeTrue();
        expect(boton(f, 'Enviarme una prueba')?.disabled).toBeTrue();
        expect(texto(f)).toContain('El envío desde SICE está apagado en este ambiente');
    });

    it('el jefe ve vista previa e historial sin descargar ni enviar', () => {
        const f = crear(ROL.JEFE);
        expect(texto(f)).toContain('Estatus semanal (demo)');
        expect(boton(f, 'Descargar para Outlook (.eml)')).toBeUndefined();
        expect(boton(f, 'Enviar desde SICE')).toBeUndefined();
    });

    it('sin destinatarios no deja descargar y lo dice', () => {
        api.vistaPrevia.and.returnValue(of(vista({ para: [], cc: [] })));
        const f = crear(ROL.OPERATIVO);
        expect(boton(f, 'Descargar para Outlook (.eml)')?.disabled).toBeTrue();
        expect(texto(f)).toContain('Sin destinatarios');
    });

    it('descarga el .eml, avisa y recarga el historial', () => {
        api.descargarEml.and.returnValue(of({ nombre: 'Estatus Cartillas demo.eml', datos: new Blob(['X-Unsent: 1']) }));
        const f = crear(ROL.OPERATIVO);
        const clic = spyOn(HTMLAnchorElement.prototype, 'click');
        boton(f, 'Descargar para Outlook (.eml)')!.click();
        f.detectChanges();
        expect(clic).toHaveBeenCalled();
        expect(texto(f)).toContain('Se descargó «Estatus Cartillas demo.eml»');
        expect(api.historial).toHaveBeenCalledTimes(2);
    });

    it('enviar pide confirmación nombrando a quién va, y solo envía si se confirma', () => {
        api.vistaPrevia.and.returnValue(of(vista({ isSmtpHabilitado: true })));
        api.enviar.and.returnValue(of('Se envió el correo (demo).'));
        const f = crear(ROL.OPERATIVO);
        boton(f, 'Enviar desde SICE')!.click();
        const [modelo, accion] = modal.showDialog.calls.mostRecent().args as unknown as [{ mensajeModel: { mensaje: string } }, (c: boolean) => void];
        expect(modelo.mensajeModel.mensaje).toContain('lider.demo@ejemplo.mx con copia a jefa.demo@ejemplo.mx');
        expect(api.enviar).not.toHaveBeenCalled();
        accion(false);
        expect(api.enviar).not.toHaveBeenCalled();
        accion(true);
        f.detectChanges();
        expect(api.enviar).toHaveBeenCalledWith(3, false);
        expect(texto(f)).toContain('Se envió el correo (demo).');
    });

    it('un 409 del micro se muestra en la pantalla; un 503 lo deja al interceptor', () => {
        api.descargarEml.and.returnValue(throwError(() => new ErrorApi('Tu cuenta no tiene correo.', 409, 'CUENTA_SIN_CORREO', 'http', 409)));
        const f = crear(ROL.OPERATIVO);
        boton(f, 'Descargar para Outlook (.eml)')!.click();
        f.detectChanges();
        expect(texto(f)).toContain('Tu cuenta no tiene correo.');

        api.descargarEml.and.returnValue(throwError(() => new ErrorApi('Apagado (demo).', 503, 'X', 'http', 503)));
        boton(f, 'Descargar para Outlook (.eml)')!.click();
        f.detectChanges();
        expect(texto(f)).not.toContain('Apagado (demo).');
    });

    it('si el micro no encuentra el proyecto, lo dice y no pinta un historial vacío', () => {
        api.vistaPrevia.and.returnValue(throwError(() => new ErrorApi('No existe el proyecto 3.', 404, 'RESOURCE_NOT_FOUND', 'http', 404)));
        api.historial.and.returnValue(of(pagina([])));
        const f = crear(ROL.OPERATIVO);
        expect(texto(f)).toContain('No existe el proyecto 3.');
        expect(texto(f)).not.toContain('Historial de envíos');
    });
});
