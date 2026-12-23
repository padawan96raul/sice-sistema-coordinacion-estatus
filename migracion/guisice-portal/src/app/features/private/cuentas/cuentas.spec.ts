import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { ErrorApi, Pagina } from '../../../core/api/api-tablero.service';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { Cuenta } from './cuenta.model';
import { Cuentas } from './cuentas';
import { ModoAutenticacionService } from '../../../core/auth/modo-autenticacion.service';
import { CuentasApiService } from './cuentas-api.service';

const cuenta = (id: number, usuario: string, cveRol: 'operativo' | 'jefe' = 'operativo', pendiente = false): Cuenta => ({
    idCuenta: id, usuario, nombre: `${usuario} (demo)`, correo: null, cveRol, rol: cveRol === 'jefe' ? 'Jefe de área' : 'Operativo',
    isPendiente: pendiente, ultimoAcceso: null,
});

describe('Cuentas', () => {
    let api: jasmine.SpyObj<CuentasApiService>;
    let modal: jasmine.SpyObj<ModalDialogService>;

    function crear(local = false): ComponentFixture<Cuentas> {
        TestBed.configureTestingModule({
            imports: [Cuentas],
            providers: [
                { provide: ModoAutenticacionService, useValue: { modo: () => null, isLocal: () => local, cargar: () => of(null) } },
                { provide: CuentasApiService, useValue: api },
                { provide: ModalDialogService, useValue: modal },
                { provide: SesionService, useValue: { obtenerUsuarioSesion: () => ({ matricula: 'jefa.demo' }), tieneRol: () => true } },
            ],
        });
        const f = TestBed.createComponent(Cuentas);
        f.detectChanges();
        return f;
    }

    const raiz = (f: ComponentFixture<Cuentas>) => f.nativeElement as HTMLElement;
    const texto = (f: ComponentFixture<Cuentas>) => raiz(f).textContent ?? '';
    const fila = (f: ComponentFixture<Cuentas>, usuario: string) =>
        Array.from(raiz(f).querySelectorAll('tbody tr')).find(tr => tr.textContent?.includes(usuario))!;
    const botonEn = (el: Element, etiqueta: string) =>
        Array.from(el.querySelectorAll('button')).find(b => b.textContent?.trim() === etiqueta) as HTMLButtonElement | undefined;
    const escribir = (f: ComponentFixture<Cuentas>, sel: string, valor: string) => {
        const el = raiz(f).querySelector<HTMLInputElement>(sel)!;
        el.value = valor;
        el.dispatchEvent(new Event('input'));
    };

    beforeEach(() => {
        api = jasmine.createSpyObj<CuentasApiService>('CuentasApiService', ['listar', 'registrar', 'actualizar', 'darDeBaja', 'restablecerContrasena']);
        modal = jasmine.createSpyObj<ModalDialogService>('ModalDialogService', ['showDialog']);
        const pagina = { content: [cuenta(1, 'eva.demo', 'operativo', true), cuenta(2, 'jefa.demo', 'jefe'), cuenta(3, 'ana.demo')], totalElements: 3, pageNumber: 0, last: true } as unknown as Pagina<Cuenta>;
        api.listar.and.returnValue(of(pagina));
    });

    it('muestra las cuentas, marca la pendiente y la propia', () => {
        const f = crear();
        expect(texto(f)).toContain('3 cuenta(s) · 1 por aprobar');
        expect(fila(f, 'eva.demo').textContent).toContain('Por aprobar');
        expect(botonEn(fila(f, 'eva.demo'), 'Aprobar')).toBeTruthy();
        expect(fila(f, 'jefa.demo').textContent).toContain('(tú)');
        expect(texto(f)).toContain('Nunca');
    });

    it('la jefa no ve la baja de su propia cuenta y no puede cambiar su rol', () => {
        const f = crear();
        expect(botonEn(fila(f, 'jefa.demo'), 'Dar de baja')).toBeUndefined();
        expect(botonEn(fila(f, 'ana.demo'), 'Dar de baja')).toBeTruthy();
        botonEn(fila(f, 'jefa.demo'), 'Editar')!.click();
        f.detectChanges();
        expect(raiz(f).querySelector<HTMLSelectElement>('#cveRol')!.disabled).toBeTrue();
        expect(raiz(f).querySelector<HTMLInputElement>('#usuario')!.disabled).toBeTrue();
        expect(texto(f)).toContain('No puedes cambiar tu propio rol');
    });

    it('no da de alta un usuario con dominio', () => {
        const f = crear();
        botonEn(raiz(f), 'Nueva cuenta')!.click();
        f.detectChanges();
        escribir(f, '#usuario', 'IMSS\\luis.demo');
        escribir(f, '#nombreCuenta', 'Luis (demo)');
        botonEn(raiz(f), 'Guardar')!.click();
        f.detectChanges();
        expect(api.registrar).not.toHaveBeenCalled();
        expect(texto(f)).toContain('sin dominio');
    });

    it('da de alta, avisa que entra con su cuenta de red y recarga', () => {
        api.registrar.and.returnValue(of(cuenta(4, 'luis.demo')));
        const f = crear();
        botonEn(raiz(f), 'Nueva cuenta')!.click();
        f.detectChanges();
        escribir(f, '#usuario', 'luis.demo');
        escribir(f, '#nombreCuenta', 'Luis (demo)');
        botonEn(raiz(f), 'Guardar')!.click();
        f.detectChanges();
        expect(api.registrar).toHaveBeenCalledWith(jasmine.objectContaining({ usuario: 'luis.demo', nombre: 'Luis (demo)', cveRol: 'operativo' }));
        expect(texto(f)).toContain('Entra con su usuario y contraseña de red.');
        expect(api.listar).toHaveBeenCalledTimes(2);
    });

    it('aprobar manda la cuenta con la marca de aprobación', () => {
        api.actualizar.and.returnValue(of(cuenta(1, 'eva.demo')));
        const f = crear();
        botonEn(fila(f, 'eva.demo'), 'Aprobar')!.click();
        f.detectChanges();
        expect(api.actualizar).toHaveBeenCalledWith(1, jasmine.objectContaining({ usuario: 'eva.demo' }), true);
        expect(texto(f)).toContain('ya puede entrar a SICE');
    });

    it('la baja pide confirmación y un 409 del back se pinta en la pantalla', () => {
        api.darDeBaja.and.returnValue(throwError(() => new ErrorApi('No puedes darte de baja a ti mismo.', 409, 'CONFLICT')));
        const f = crear();
        botonEn(fila(f, 'ana.demo'), 'Dar de baja')!.click();
        expect(api.darDeBaja).not.toHaveBeenCalled();
        const responder = modal.showDialog.calls.mostRecent().args[1]!;
        responder(false);
        expect(api.darDeBaja).not.toHaveBeenCalled();
        responder(true);
        f.detectChanges();
        expect(api.darDeBaja).toHaveBeenCalledWith(3);
        expect(texto(f)).toContain('No puedes darte de baja a ti mismo.');
    });

    it('con Directorio Activo no ofrece restablecer contraseña', () => {
        const f = crear();
        expect(botonEn(fila(f, 'ana.demo'), 'Restablecer contraseña')).toBeUndefined();
    });

    it('en el servidor del equipo el alta muestra la contraseña temporal una vez', () => {
        api.registrar.and.returnValue(of({ ...cuenta(4, 'luis.demo'), contrasenaTemporal: 'Abc234defg' }));
        const f = crear(true);
        botonEn(raiz(f), 'Nueva cuenta')!.click(); f.detectChanges();
        escribir(f, '#usuario', 'luis.demo'); escribir(f, '#nombreCuenta', 'Luis (demo)'); f.detectChanges();
        raiz(f).querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit')); f.detectChanges();
        expect(texto(f)).toContain('Abc234defg');
        expect(texto(f)).not.toContain('contraseña de red.');
        botonEn(raiz(f), 'Ya la entregué')!.click(); f.detectChanges();
        expect(texto(f)).not.toContain('Abc234defg');
    });

    it('restablecer pide confirmación, no aplica a la propia y muestra la temporal', () => {
        api.restablecerContrasena.and.returnValue(of({ ...cuenta(3, 'ana.demo'), contrasenaTemporal: 'Xyz567hjkm' }));
        const f = crear(true);
        expect(botonEn(fila(f, 'jefa.demo'), 'Restablecer contraseña')).toBeUndefined();
        botonEn(fila(f, 'ana.demo'), 'Restablecer contraseña')!.click();
        expect(api.restablecerContrasena).not.toHaveBeenCalled();
        modal.showDialog.calls.mostRecent().args[1]!(true); f.detectChanges();
        expect(api.restablecerContrasena).toHaveBeenCalledWith(3);
        expect(texto(f)).toContain('Xyz567hjkm');
    });
});
