import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { ErrorApi, Pagina } from '../../../core/api/api-tablero.service';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { ROL } from '../../../shared/constants/roles';
import { Equipo } from './equipo';
import { TfsApiService } from '../tfs/tfs-api.service';
import { CopiaJefeApiService } from './componentes/copia-jefe/copia-jefe-api.service';
import { EquipoApiService } from './equipo-api.service';
import { Incidencia, ProyectoEquipo, ResumenEquipo, VistaResumenJefe } from './equipo.model';

const proyecto = (cambios: Partial<ProyectoEquipo> = {}): ProyectoEquipo => ({
    id_proyecto: 3, nom_proyecto: 'Cartillas (demo)', cve_cuenta: 'ana.demo', nom_cuenta: 'Ana (demo)', ind_activo: true,
    nom_sprint: 'Sprint 1', cve_fuente_avance: 'cp', num_avance_hechas: 5, num_avance_total: 8, por_avance: 62, num_hallazgos: 10,
    num_hallazgos_abiertos: 4, stp_ultimo_envio: null, ind_ultimo_sin_cambios: false, stp_proximo_envio: '2026-12-22T17:30:00-06:00',
    ind_sin_actualizar: true, cve_alerta: 'por_enviar_sin_cambios', ...cambios,
});

const resumen = (cambios: Partial<ResumenEquipo> = {}): ResumenEquipo => ({
    kpi: { num_operativos: 2, num_proyectos_activos: 1, por_avance: 62, num_hallazgos_abiertos: 4, num_hallazgos_cerrados: 6,
        por_hallazgos_cerrados: 60, num_envios_semana: 1, num_errores: 0, num_alertas: 1 },
    operativos: [{ cve_cuenta: 'ana.demo', nom_cuenta: 'Ana (demo)', ref_correo: null, num_proyectos: 1, num_activos: 1, por_avance: 62,
        num_hallazgos_abiertos: 4, stp_ultimo_envio: null, num_errores: 0 },
        { cve_cuenta: 'otro.demo', nom_cuenta: 'Otro (demo)', ref_correo: null, num_proyectos: 0, num_activos: 0, por_avance: null,
            num_hallazgos_abiertos: 0, stp_ultimo_envio: null, num_errores: 0 }],
    proyectos: [proyecto()],
    sprints: [{ nom_sprint: 'Sprint 1', num_proyectos: 1, por_avance: 62, num_hallazgos_abiertos: 4, num_hallazgos_cerrados: 6 }],
    alertas: { por_enviar: [{ id_proyecto: 3, nom_proyecto: 'Cartillas (demo)', cve_cuenta: 'ana.demo', nom_cuenta: 'Ana (demo)', stp_envio: null,
        des_asunto: null, stp_proximo_envio: '2026-12-22T17:30:00-06:00', fec_ultimo_envio: null }], sin_cambios: [], conexion: [], no_salieron: [] },
    num_aviso_horas: 48,
    ...cambios,
});

const incidencia: Incidencia = {
    num_item_tfs: 501, des_titulo: 'No guarda (demo)', nom_estado: 'Active', nom_asignado: null, nom_severidad: '2 - High', nom_area: null,
    stp_creado: null, ref_url: 'https://tfs.ejemplo.mx/501', id_proyecto: 3, nom_proyecto: 'Cartillas (demo)', cve_cuenta: 'ana.demo', nom_cuenta: 'Ana (demo)',
};

const vistaJefe = (cambios: Partial<VistaResumenJefe> = {}): VistaResumenJefe => ({
    des_asunto: 'Resumen de avance del equipo - Semana del 21 al 25 de diciembre', ref_para: ['jefa.demo@ejemplo.mx'],
    des_html: '<p style="color:#006657">Resumen (demo)</p>', num_proyectos_activos: 1, ind_smtp_habilitado: true,
    ind_programador_habilitado: true, ind_resumen_activo: true, nom_dias: ['Viernes'], num_dias: [4], ref_hora: '19:00', ref_ultimo: null,
    ref_para_configurado: null, avisos: [], ...cambios,
});

const pagina = <T>(items: T[]) => ({ content: items, totalElements: items.length, pageNumber: 0, last: true }) as unknown as Pagina<T>;

describe('Equipo', () => {
    let api: jasmine.SpyObj<EquipoApiService>;
    let modal: jasmine.SpyObj<ModalDialogService>;
    let tfsApi: jasmine.SpyObj<TfsApiService>;
    let copiaApi: jasmine.SpyObj<CopiaJefeApiService>;

    function crear(rol: string): ComponentFixture<Equipo> {
        TestBed.configureTestingModule({
            imports: [Equipo],
            providers: [
                provideRouter([]),
                { provide: EquipoApiService, useValue: api },
                { provide: ModalDialogService, useValue: modal },
                { provide: TfsApiService, useValue: tfsApi },
                { provide: CopiaJefeApiService, useValue: copiaApi },
                { provide: SesionService, useValue: { tieneRol: (...roles: string[]) => roles.includes(rol) } },
            ],
        });
        const f = TestBed.createComponent(Equipo);
        f.detectChanges();
        return f;
    }

    const raiz = (f: ComponentFixture<Equipo>) => f.nativeElement as HTMLElement;
    const texto = (f: ComponentFixture<Equipo>) => raiz(f).textContent ?? '';
    const boton = (f: ComponentFixture<Equipo>, etiqueta: string) =>
        Array.from(raiz(f).querySelectorAll('button')).find(b => b.textContent?.trim() === etiqueta) as HTMLButtonElement | undefined;
    const encabezados = (f: ComponentFixture<Equipo>) => Array.from(raiz(f).querySelectorAll('h2')).map(h => h.textContent?.trim());

    beforeEach(() => {
        api = jasmine.createSpyObj<EquipoApiService>('EquipoApiService', ['resumen', 'incidencias', 'filtrosIncidencias', 'semanas', 'opinar', 'evaluaciones', 'resumenJefe', 'enviarResumenJefe', 'configurarResumenJefe']);
        modal = jasmine.createSpyObj<ModalDialogService>('ModalDialogService', ['showDialog']);
        copiaApi = jasmine.createSpyObj<CopiaJefeApiService>('CopiaJefeApiService', ['consultar', 'guardar']);
        copiaApi.consultar.and.returnValue(of({ ind_activa: true, destinatarios: [], avisos: [] }));
        tfsApi = jasmine.createSpyObj<TfsApiService>('TfsApiService', ['sincronizacionAutomatica', 'guardarSincronizacionAutomatica']);
        tfsApi.sincronizacionAutomatica.and.returnValue(of({ num_minutos: 60, ind_configurado: false, ind_programador: true, ind_tfs_habilitado: true,
            num_minutos_omision: 60, num_minutos_maximo: 1440 }));
        api.resumenJefe.and.returnValue(of(vistaJefe()));
        api.resumen.and.returnValue(of(resumen()));
        api.incidencias.and.returnValue(of(pagina([incidencia])));
        api.filtrosIncidencias.and.returnValue(of({ severidades: ['2 - High'], estados: ['Active'], asignados: [] }));
        api.evaluaciones.and.returnValue(of(pagina([])));
    });

    it('el jefe ve indicadores, alertas con su responsable, operativos y opiniones', () => {
        const f = crear(ROL.JEFE);
        expect(texto(f)).toContain('Hallazgos cerrados (6)');
        expect(texto(f)).toContain('Saldrían sin cambios (próximas 48 h)');
        expect(texto(f)).toContain('Por enviar sin cambios');
        expect(encabezados(f)).toContain('Operativos');
        expect(texto(f)).toContain('Sin proyectos activos');
        expect(api.evaluaciones).toHaveBeenCalledWith('equipo', 0, 10);
        expect(texto(f)).toContain('Opiniones del equipo sobre esta pantalla');
    });

    it('el operativo no ve la tabla de operativos ni las opiniones de otros', () => {
        const f = crear(ROL.OPERATIVO);
        expect(encabezados(f)).not.toContain('Operativos');
        expect(api.evaluaciones).not.toHaveBeenCalled();
        expect(texto(f)).not.toContain('Opiniones del equipo');
        expect(texto(f)).toContain('Tu avance');
    });

    it('sin alertas lo dice con las horas del aviso', () => {
        api.resumen.and.returnValue(of(resumen({ alertas: { por_enviar: [], sin_cambios: [], conexion: [], no_salieron: [] }, proyectos: [proyecto({ cve_alerta: null })] })));
        const f = crear(ROL.JEFE);
        expect(texto(f)).toContain('Sin alertas: ningún estatus saldrá igual que el anterior en las próximas 48 horas.');
    });

    it('el jefe ve quién no tiene contraseña del Instituto vigente; el operativo, un enlace a la suya', () => {
        const conexion = [
            { cve_cuenta: 'ana.demo', nom_cuenta: 'Ana (demo)', cve_estado: 'rechazada' as const, stp_desde: '2026-12-28T10:00:00-06:00', num_proyectos_activos: 2 },
            { cve_cuenta: 'luis.demo', nom_cuenta: 'Luis (demo)', cve_estado: 'sin_capturar' as const, stp_desde: null, num_proyectos_activos: 1 },
        ];
        api.resumen.and.returnValue(of(resumen({ alertas: { por_enviar: [], sin_cambios: [], conexion, no_salieron: [] } })));
        const f = crear(ROL.JEFE);
        const grupo = (f.nativeElement as HTMLElement).querySelector('#alertas-conexion')!;
        const t = (grupo.textContent ?? '').replace(/\s+/g, ' ');
        expect(t).toContain('Sin contraseña del Instituto vigente');
        expect(t).toMatch(/Ana \(demo\) · rechazada · desde 28\/12 \d\d:\d\d · 2 proyectos activos/);
        expect(t).toContain('Luis (demo) · sin capturar · 1 proyecto activo');
        expect(texto(f)).not.toContain('Sin alertas');

        TestBed.resetTestingModule();
        api.resumen.and.returnValue(of(resumen({ alertas: { por_enviar: [], sin_cambios: [], conexion: [conexion[0]], no_salieron: [] } })));
        const g = crear(ROL.OPERATIVO);
        const enlace = (g.nativeElement as HTMLElement).querySelector('#alertas-conexion a') as HTMLAnchorElement;
        expect(enlace.textContent).toContain('Tu contraseña');
        expect(enlace.getAttribute('href')).toContain('mi-conexion');
    });

    it('avisa los estatus que no salieron: el que falló con su detalle y el programado que no quedó registrado', () => {
        const no_salieron = [
            { id_proyecto: 3, nom_proyecto: 'Cartillas (demo)', cve_cuenta: 'ana.demo', nom_cuenta: 'Ana (demo)', cve_motivo: 'sin_registro' as const,
              stp_intento: null, ref_hora_envio: '10:00', des_detalle: null },
            { id_proyecto: 4, nom_proyecto: 'Portal (demo)', cve_cuenta: 'luis.demo', nom_cuenta: 'Luis (demo)', cve_motivo: 'error' as const,
              stp_intento: '2026-12-28T10:00:00-06:00', ref_hora_envio: '09:00', des_detalle: 'El servidor de correo no respondió.' },
        ];
        api.resumen.and.returnValue(of(resumen({ alertas: { por_enviar: [], sin_cambios: [], conexion: [], no_salieron } })));
        const f = crear(ROL.JEFE);
        const grupo = (f.nativeElement as HTMLElement).querySelector('#alertas-no-salieron')!;
        const t = (grupo.textContent ?? '').replace(/\s+/g, ' ');
        expect(t).toContain('No salieron: revisa y envía a mano');
        expect(t).toContain('Cartillas (demo) · Ana (demo) · el envío programado de hoy 10:00 no quedó registrado');
        expect(t).toMatch(/Portal \(demo\) · Luis \(demo\) · falló el 28\/12 \d\d:\d\d · El servidor de correo no respondió\./);
        expect(grupo.querySelectorAll('a').length).toBe(2);
        expect(texto(f)).not.toContain('Sin alertas');
    });

    it('filtrar por severidad vuelve a la primera página con el filtro, y se puede quitar', () => {
        const f = crear(ROL.JEFE);
        const severidad = Array.from(raiz(f).querySelectorAll('.filtros select'))[2] as HTMLSelectElement;
        severidad.value = '2 - High';
        severidad.dispatchEvent(new Event('change'));
        f.detectChanges();
        expect(api.incidencias).toHaveBeenCalledWith({ severidad: '2 - High' }, 0, 20);
        boton(f, 'Quitar filtros')!.click();
        f.detectChanges();
        expect(api.incidencias.calls.mostRecent().args[0]).toEqual({});
        expect(boton(f, 'Quitar filtros')).toBeUndefined();
    });

    it('la tendencia pide las semanas del proyecto y un 404 se muestra en la tarjeta', () => {
        api.semanas.and.returnValue(throwError(() => new ErrorApi('No existe el proyecto 3.', 404, 'RESOURCE_NOT_FOUND', 'http', 404)));
        const f = crear(ROL.OPERATIVO);
        boton(f, 'Tendencia')!.click();
        f.detectChanges();
        expect(api.semanas).toHaveBeenCalledWith(3);
        expect(texto(f)).toContain('Tendencia de las últimas 12 semanas · Cartillas (demo)');
        expect(texto(f)).toContain('No existe el proyecto 3.');
    });

    it('la opinión se envía solo después de elegir una, y limpia el formulario', () => {
        api.opinar.and.returnValue(of('Gracias: se guardó tu opinión.'));
        const f = crear(ROL.OPERATIVO);
        expect(boton(f, 'Enviar opinión')!.disabled).toBeTrue();
        boton(f, 'Hay que mejorarla')!.click();
        f.detectChanges();
        const area = raiz(f).querySelector('textarea') as HTMLTextAreaElement;
        area.value = 'Más filtros (demo)';
        area.dispatchEvent(new Event('input'));
        boton(f, 'Enviar opinión')!.click();
        f.detectChanges();
        expect(api.opinar).toHaveBeenCalledWith('equipo', 'mejorar', 'Más filtros (demo)');
        expect(texto(f)).toContain('Gracias: se guardó tu opinión.');
        expect(boton(f, 'Enviar opinión')!.disabled).toBeTrue();
    });

    it('el jefe ve el resumen en un iframe sin permisos y lo envía solo después de confirmar a quién va', () => {
        api.enviarResumenJefe.and.returnValue(of('Resumen enviado a jefa.demo@ejemplo.mx.'));
        const f = crear(ROL.JEFE);
        expect(texto(f)).toContain('Automático: Viernes a las 19:00.');
        const marco = raiz(f).querySelector('.resumen-jefe-marco') as HTMLIFrameElement;
        expect(marco.getAttribute('sandbox')).toBe('');
        expect(marco.getAttribute('srcdoc')).toContain('style="color:#006657"');

        boton(f, 'Enviar ahora')!.click();
        const [modelo, accion] = modal.showDialog.calls.mostRecent().args as unknown as [{ mensajeModel: { mensaje: string } }, (c: boolean) => void];
        expect(modelo.mensajeModel.mensaje).toContain('a jefa.demo@ejemplo.mx. ¿Lo envío?');
        accion(false);
        expect(api.enviarResumenJefe).not.toHaveBeenCalled();
        accion(true);
        f.detectChanges();
        expect(api.enviarResumenJefe).toHaveBeenCalledTimes(1);
        expect(texto(f)).toContain('Resumen enviado a jefa.demo@ejemplo.mx.');
        expect(api.resumenJefe).toHaveBeenCalledTimes(2);
    });

    it('con el relay apagado el botón queda deshabilitado y se ven los avisos; el operativo no ve la tarjeta', () => {
        api.resumenJefe.and.returnValue(of(vistaJefe({ ind_smtp_habilitado: false, avisos: ['El envío desde SICE no está habilitado en este ambiente (relay SMTP apagado).'] })));
        const f = crear(ROL.JEFE);
        expect(boton(f, 'Enviar ahora')!.disabled).toBeTrue();
        expect(texto(f)).toContain('relay SMTP apagado');
        TestBed.resetTestingModule();
        const g = crear(ROL.OPERATIVO);
        expect(api.resumenJefe).toHaveBeenCalledTimes(1);
        expect(boton(g, 'Enviar ahora')).toBeUndefined();
        // La tarjeta de sincronización de TFS tampoco: ni se pinta ni se pide (el micro le respondería 403).
        expect(raiz(g).querySelector('app-sincronizacion-tfs')).toBeNull();
        expect(tfsApi.sincronizacionAutomatica).toHaveBeenCalledTimes(1);
        expect(raiz(g).querySelector('app-copia-jefe')).toBeNull();
        expect(copiaApi.consultar).toHaveBeenCalledTimes(1);
    });

    it('el jefe configura días, hora y destinatarios; sin días no puede guardar', () => {
        api.configurarResumenJefe.and.returnValue(of('Se guardó la configuración del resumen.'));
        const f = crear(ROL.JEFE);
        boton(f, 'Configurar')!.click();
        f.detectChanges();
        const dias = Array.from(raiz(f).querySelectorAll('.resumen-jefe-dias input')) as HTMLInputElement[];
        expect(dias.map(d => d.checked)).toEqual([false, false, false, false, true, false, false]);
        dias[4].click();
        f.detectChanges();
        expect(texto(f)).toContain('Elige al menos un día.');
        expect(boton(f, 'Guardar')!.disabled).toBeTrue();
        dias[0].click();
        dias[2].click();
        const hora = raiz(f).querySelector('.resumen-jefe-config input[type=time]') as HTMLInputElement;
        hora.value = '18:30';
        hora.dispatchEvent(new Event('input'));
        const para = raiz(f).querySelector('.resumen-jefe-config input[type=text]') as HTMLInputElement;
        para.value = '  jefa.demo@ejemplo.mx  ';
        para.dispatchEvent(new Event('input'));
        f.detectChanges();
        boton(f, 'Guardar')!.click();
        f.detectChanges();
        expect(api.configurarResumenJefe).toHaveBeenCalledWith({ ind_activo: true, num_dias: [0, 2], ref_hora: '18:30', ref_para: 'jefa.demo@ejemplo.mx' });
        expect(texto(f)).toContain('Se guardó la configuración del resumen.');
        expect(raiz(f).querySelector('.resumen-jefe-config')).toBeNull();
        expect(api.resumenJefe).toHaveBeenCalledTimes(2);
    });
});
