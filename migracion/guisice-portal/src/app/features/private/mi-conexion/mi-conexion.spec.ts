import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { Private } from '../private';
import { MiConexion } from './mi-conexion';
import { ConexionApi } from './mi-conexion.model';
import { MiConexionService } from './mi-conexion.service';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';

const SIN_CAPTURAR: ConexionApi = {
    ref_usuario: 'ana.demo', ind_capturada: false, stp_actualizada: null, num_dias: null, ind_vencida: false,
    stp_rechazo_tfs: null, stp_rechazo_correo: null, ind_pedir: true,
    des_motivo: 'Captura tu contraseña del Instituto para que SICE consulte TFS y envíe tu correo.',
};
const RECHAZADA: ConexionApi = {
    ...SIN_CAPTURAR, ind_capturada: true, stp_actualizada: '2026-12-01T15:00:00Z', num_dias: 21, stp_rechazo_tfs: '2026-12-22T15:00:00Z',
    des_motivo: 'TFS rechazó tu contraseña. Si ya la cambiaste en el Instituto, escribe la nueva.',
};

describe('MiConexionService', () => {
    let servicio: MiConexionService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
        servicio = TestBed.inject(MiConexionService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('consulta sin caché, guarda con PUT y deja el estado en la señal', () => {
        servicio.consultar().subscribe();
        http.expectOne(API.MI_CONEXION).flush({ success: true, code: 200, businessMessage: '', data: SIN_CAPTURAR });
        expect(servicio.estado()?.ind_pedir).toBeTrue();
        servicio.consultar().subscribe();
        http.expectOne(API.MI_CONEXION).flush({ success: true, code: 200, businessMessage: '', data: SIN_CAPTURAR });

        let mensaje = '';
        servicio.guardar('ana.demo', 'Demo-1234').subscribe(m => (mensaje = m));
        const put = http.expectOne(API.MI_CONEXION);
        expect(put.request.method).toBe('PUT');
        expect(put.request.body).toEqual({ ref_usuario: 'ana.demo', password: 'Demo-1234' });
        put.flush({ success: true, code: 200, businessMessage: 'Se guardó.', data: { ...SIN_CAPTURAR, ind_capturada: true, ind_pedir: false } });
        expect(mensaje).toBe('Se guardó.');
        expect(servicio.estado()?.ind_pedir).toBeFalse();
    });

    it('quitar mi contraseña va con DELETE y deja el estado sin capturar', () => {
        let mensaje = '';
        servicio.quitar().subscribe(m => (mensaje = m));
        const del = http.expectOne(API.MI_CONEXION);
        expect(del.request.method).toBe('DELETE');
        del.flush({ success: true, code: 200, businessMessage: 'Se quitó tu contraseña del Instituto.', data: SIN_CAPTURAR });
        expect(mensaje).toBe('Se quitó tu contraseña del Instituto.');
        expect(servicio.estado()?.ind_capturada).toBeFalse();
    });

    it('un success:false se convierte en ErrorApi', () => {
        let error: ErrorApi | undefined;
        servicio.guardar('ana.demo', '').subscribe({ error: e => (error = e) });
        http.expectOne(API.MI_CONEXION).flush({ success: false, code: 400, businessMessage: 'Escribe tu contraseña del Instituto.', data: null });
        expect(error?.message).toBe('Escribe tu contraseña del Instituto.');
    });
});

describe('MiConexion', () => {
    let api: jasmine.SpyObj<MiConexionService>;
    let modal: jasmine.SpyObj<ModalDialogService>;
    const raiz = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;
    const texto = (f: ComponentFixture<unknown>) => (raiz(f).textContent ?? '').replace(/\s+/g, ' ');

    function crear(estado: ConexionApi): ComponentFixture<MiConexion> {
        modal = jasmine.createSpyObj<ModalDialogService>('ModalDialogService', ['showDialog']);
        TestBed.configureTestingModule({
            imports: [MiConexion],
            providers: [provideHttpClient(), provideHttpClientTesting(), { provide: ModalDialogService, useValue: modal }],
        });
        const servicio = TestBed.inject(MiConexionService);
        spyOn(servicio, 'quitar').and.callFake(() => { servicio.estado.set(SIN_CAPTURAR); return of('Se quitó tu contraseña del Instituto.'); });
        spyOn(servicio, 'consultar').and.callFake(() => { servicio.estado.set(estado); return of(estado); });
        spyOn(servicio, 'guardar').and.callFake(() => {
            servicio.estado.set({ ...estado, ind_capturada: true, ind_pedir: false, stp_rechazo_tfs: null, des_motivo: null });
            return of('Se guardó tu contraseña del Instituto.');
        });
        api = servicio as jasmine.SpyObj<MiConexionService>;
        const f = TestBed.createComponent(MiConexion);
        f.detectChanges();
        return f;
    }

    it('sin capturar propone el usuario de SICE y no deja guardar sin contraseña', () => {
        const f = crear(SIN_CAPTURAR);
        expect((raiz(f).querySelector('#conexion-usuario') as HTMLInputElement).value).toBe('ana.demo');
        expect(texto(f)).toContain('Sin capturar');
        const boton = raiz(f).querySelector('button[type=submit]') as HTMLButtonElement;
        expect(boton.disabled).toBeTrue();
    });

    it('sin capturar no ofrece quitarla', () => {
        const f = crear(SIN_CAPTURAR);
        expect(raiz(f).querySelector('#conexion-quitar')).toBeNull();
    });

    it('quitar mi contraseña pide confirmación y solo al aceptar la quita', () => {
        const f = crear(RECHAZADA);
        (raiz(f).querySelector('#conexion-quitar') as HTMLButtonElement).click();
        expect(modal.showDialog).toHaveBeenCalled();
        const responder = modal.showDialog.calls.mostRecent().args[1]!;
        responder(false);
        expect(api.quitar).not.toHaveBeenCalled();
        responder(true);
        f.detectChanges();
        expect(api.quitar).toHaveBeenCalled();
        expect(texto(f)).toContain('Se quitó tu contraseña del Instituto.');
        expect(texto(f)).toContain('Sin capturar');
        expect(raiz(f).querySelector('#conexion-quitar')).toBeNull();
    });

    it('rechazada por TFS dice por qué, guarda la nueva y vacía el campo', () => {
        const f = crear(RECHAZADA);
        expect(texto(f)).toContain('Rechazada');
        expect(texto(f)).toContain('TFS rechazó tu contraseña');
        expect(texto(f)).toContain('Contraseña nueva del Instituto');
        const campo = raiz(f).querySelector('#conexion-password') as HTMLInputElement;
        campo.value = 'Nueva-1234';
        campo.dispatchEvent(new Event('input'));
        f.detectChanges();
        (raiz(f).querySelector('button[type=submit]') as HTMLButtonElement).click();
        f.detectChanges();
        expect(api.guardar).toHaveBeenCalledWith('ana.demo', 'Nueva-1234');
        expect(texto(f)).toContain('Se guardó tu contraseña del Instituto.');
        expect(texto(f)).toContain('Vigente');
        expect((raiz(f).querySelector('#conexion-password') as HTMLInputElement).value).toBe('');
    });

    it('el layout privado avisa en las demás pantallas y lleva a Mi conexión', () => {
        TestBed.configureTestingModule({ imports: [Private], providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
        const servicio = TestBed.inject(MiConexionService);
        spyOn(servicio, 'consultar').and.callFake(() => { servicio.estado.set(RECHAZADA); return of(RECHAZADA); });
        const f = TestBed.createComponent(Private);
        f.detectChanges();
        const aviso = raiz(f).querySelector('#aviso-conexion');
        expect(aviso?.textContent).toContain('TFS rechazó tu contraseña');
        expect(aviso?.querySelector('a')?.getAttribute('href')).toBe('/privado/mi-conexion');
        expect(aviso?.textContent).toContain('Actualizar mi contraseña');
    });
});
