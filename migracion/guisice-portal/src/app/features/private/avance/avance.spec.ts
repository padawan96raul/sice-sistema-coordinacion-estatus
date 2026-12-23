import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { ROL } from '../../../shared/constants/roles';
import { AvanceCaptura } from './avance';
import { AvanceApiService } from './avance-api.service';
import { AVANCE } from './avance-api.service.spec';
import { aCuerpo, aFormulario, AvanceApi } from './avance.model';

describe('AvanceCaptura', () => {
    let api: jasmine.SpyObj<AvanceApiService>;
    let modal: jasmine.SpyObj<ModalDialogService>;

    function crear(rol: string, avance: AvanceApi = AVANCE): ComponentFixture<AvanceCaptura> {
        api = jasmine.createSpyObj<AvanceApiService>('AvanceApiService', ['consultar', 'guardar', 'descargarFormato', 'cargarFormato']);
        api.consultar.and.returnValue(of(avance));
        api.guardar.and.returnValue(of({ avance, mensaje: 'Avance guardado (demo).' }));
        modal = jasmine.createSpyObj<ModalDialogService>('ModalDialogService', ['showDialog']);
        TestBed.configureTestingModule({
            imports: [AvanceCaptura],
            providers: [
                provideRouter([]),
                { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ idProyecto: '3' }) } } },
                { provide: AvanceApiService, useValue: api },
                { provide: ModalDialogService, useValue: modal },
                { provide: SesionService, useValue: { tieneRol: (...roles: string[]) => roles.includes(rol) } },
            ],
        });
        const f = TestBed.createComponent(AvanceCaptura);
        f.detectChanges();
        return f;
    }

    const texto = (f: ComponentFixture<AvanceCaptura>) => (f.nativeElement as HTMLElement).textContent ?? '';
    const boton = (f: ComponentFixture<AvanceCaptura>, etiqueta: string) =>
        Array.from((f.nativeElement as HTMLElement).querySelectorAll('button')).find(b => b.textContent?.trim() === etiqueta);

    it('pinta lo guardado con los porcentajes que calculó el micro', () => {
        const f = crear(ROL.OPERATIVO);
        expect(api.consultar).toHaveBeenCalledWith(3);
        expect(texto(f)).toContain('62%');
        expect(texto(f)).toContain('% Total a reportar: 66.83');
        expect(boton(f, 'Guardar')).toBeTruthy();
    });

    it('cada selector muestra la fuente guardada, no la primera opción', () => {
        const f = crear(ROL.OPERATIVO);
        const fuente = (i: number) => (f.nativeElement as HTMLElement)
            .querySelector<HTMLSelectElement>(`select[aria-label="Actividad ${i}: de dónde sale el avance"]`)!.value;
        expect(fuente(1)).toBe('manual');
        expect(fuente(2)).toBe('ejecucion');
        expect((f.nativeElement as HTMLElement).querySelector<HTMLSelectElement>('#av-modo')!.value).toBe('promedio');
    });

    it('al editar avisa que los porcentajes son los de lo guardado y quita los que ya no aplican', () => {
        const f = crear(ROL.OPERATIVO);
        const input = (f.nativeElement as HTMLElement).querySelector<HTMLInputElement>('input[aria-label="Renglón 1: total de CP"]')!;
        input.value = '10';
        input.dispatchEvent(new Event('input'));
        f.detectChanges();
        expect(texto(f)).toContain('Hay cambios sin guardar');
        expect(texto(f)).not.toContain('62%');
    });

    it('guarda el cuerpo con los números convertidos y aplica la respuesta', () => {
        const f = crear(ROL.OPERATIVO);
        boton(f, 'Agregar renglón')!.click();
        f.detectChanges();
        boton(f, 'Guardar')!.click();
        f.detectChanges();
        const [id, cuerpo] = api.guardar.calls.mostRecent().args;
        expect(id).toBe(3);
        expect(cuerpo.ejecucion.filas.length).toBe(2);
        expect(cuerpo.ejecucion.filas[0].num_total).toBe(8);
        expect(cuerpo.ejecucion.filas[1].num_total).toBeNull();
        expect(texto(f)).toContain('Avance guardado (demo).');
        expect(texto(f)).not.toContain('Hay cambios sin guardar');
    });

    it('«Guardar y ver el correo» navega a la vista previa', () => {
        const f = crear(ROL.OPERATIVO);
        const router = TestBed.inject(Router);
        spyOn(router, 'navigate').and.resolveTo(true);
        boton(f, 'Guardar y ver el correo')!.click();
        expect(router.navigate).toHaveBeenCalledWith(['/', 'privado', 'proyectos', '3', 'correo']);
    });

    it('un número mal escrito no se manda y dice qué campo es', () => {
        const f = crear(ROL.OPERATIVO);
        const input = (f.nativeElement as HTMLElement).querySelector<HTMLInputElement>('input[aria-label="Renglón 1: exitosos"]')!;
        input.value = 'cinco';
        input.dispatchEvent(new Event('input'));
        boton(f, 'Guardar')!.click();
        f.detectChanges();
        expect(api.guardar).not.toHaveBeenCalled();
        expect(texto(f)).toContain('Renglón 1 de la ejecución, exitosos: «cinco» no es un número.');
    });

    it('el jefe ve en lectura: sin botones de guardar y con el formulario deshabilitado', () => {
        const f = crear(ROL.JEFE, { ...AVANCE, ind_editable: false });
        expect(boton(f, 'Guardar')).toBeUndefined();
        expect((f.nativeElement as HTMLElement).querySelector('fieldset')!.disabled).toBeTrue();
        expect(texto(f)).toContain('Solo lectura');
    });

    const CON_ACTIVIDADES: AvanceApi = {
        ...AVANCE,
        ind_limpiar_concluidas: false,
        estados_tarea: [
            { cve_estado_tarea: 'concluido', des_estado_tarea: 'Concluido' },
            { cve_estado_tarea: 'en_proceso', des_estado_tarea: 'En proceso' },
        ],
        sugerencias_tareas: ['Asistencia a Dailys toda la semana', 'Pruebas de regresión'],
        tareas: [
            { id_tarea: 7, des_tarea: 'UX (demo)', cve_estado_tarea: 'concluido', des_observacion: 'Se entregó prototipo', ind_recurrente: false, cve_origen: 'manual' },
            { id_tarea: 9, des_tarea: 'Bug de login (demo)', cve_estado_tarea: 'en_proceso', des_observacion: '#120 · Luis (demo)', ind_recurrente: false,
              cve_origen: 'tfs', num_item_tfs: 120 },
        ],
        casos: [
            { id_caso: 4, nom_area: 'Agendar cita', num_identificados: 12, num_disenados: 10, cve_origen: 'manual' },
            { id_caso: 5, nom_area: 'Área TFS (demo)', num_identificados: 5, num_disenados: 5, cve_origen: 'tfs' },
        ],
    };

    it('las actividades manuales se editan, las de TFS solo se ven, y al guardar van solo las manuales', () => {
        const f = crear(ROL.OPERATIVO, CON_ACTIVIDADES);
        const raiz = f.nativeElement as HTMLElement;
        expect(raiz.querySelector<HTMLSelectElement>('select[aria-label="Actividad de la semana 1: estado"]')!.value).toBe('concluido');
        expect(texto(f)).toContain('Bug de login (demo)');
        expect(texto(f)).toContain('TFS #120');
        expect(raiz.querySelectorAll('datalist#av-sugerencias option').length).toBe(2);

        boton(f, 'Agregar actividad de la semana')!.click();
        f.detectChanges();
        const desc = raiz.querySelector<HTMLInputElement>('input[aria-label="Actividad de la semana 2: descripción"]')!;
        desc.value = 'Pruebas de regresión';
        desc.dispatchEvent(new Event('input'));
        raiz.querySelector<HTMLInputElement>('input[aria-label="Actividad de la semana 2: se repite cada semana"]')!.click();
        raiz.querySelector<HTMLInputElement>('#av-limpiar')!.click();
        const ident = raiz.querySelector<HTMLInputElement>('input[aria-label="Caso de prueba 1: CP identificados"]')!;
        ident.value = '15';
        ident.dispatchEvent(new Event('input'));
        f.detectChanges();
        boton(f, 'Guardar')!.click();

        const cuerpo = api.guardar.calls.mostRecent().args[1];
        expect(cuerpo.tareas).toEqual([
            { des_tarea: 'UX (demo)', cve_estado_tarea: 'concluido', des_observacion: 'Se entregó prototipo', ind_recurrente: false },
            { des_tarea: 'Pruebas de regresión', cve_estado_tarea: 'en_proceso', des_observacion: '', ind_recurrente: true },
        ]);
        expect(cuerpo.casos).toEqual([{ nom_area: 'Agendar cita', num_identificados: 15, num_disenados: 10 }]);
        expect(cuerpo.ind_limpiar_concluidas).toBeTrue();
    });

    it('un conteo de casos mal escrito no se manda y dice cuál es', () => {
        const form = aFormulario(CON_ACTIVIDADES);
        form.casos[0].disenados = 'diez';
        expect(() => aCuerpo(form)).toThrowError('Caso de prueba 1, CP diseñados: «diez» no es un número.');
    });

    it('un conteo con separador de miles no se lee como otro número', () => {
        const form = aFormulario(CON_ACTIVIDADES);
        form.casos[0].identificados = '1,000';
        expect(() => aCuerpo(form)).toThrowError('Caso de prueba 1, CP identificados: «1,000» es un número entero de CP; escríbelo sin comas ni puntos.');
        form.casos[0].identificados = ' 1000 ';
        expect(aCuerpo(form).casos![0].num_identificados).toBe(1000);
        const conFila = aFormulario(AVANCE);
        conFila.filas[0].total = '1.200';
        expect(() => aCuerpo(conFila)).toThrowError(/Renglón 1 de la ejecución, total de CP: «1\.200» es un número entero/);
    });

    it('un porcentaje con dos separadores pide escribirlo sin el de miles', () => {
        const form = aFormulario(AVANCE);
        form.actividades[0].avance = '1.234,5';
        expect(() => aCuerpo(form)).toThrowError(/«1\.234,5» lleva más de un separador/);
    });

    it('las frases se agregan a la observación que tuvo el foco y a la nota', () => {
        const f = crear(ROL.OPERATIVO, { ...CON_ACTIVIDADES, des_nota: 'Hola', frases: { observacion: ['Sin bloqueos', '{dias_daily}\\nHorario'], nota: ['Nota (demo)'] } });
        const raiz = f.nativeElement as HTMLElement;
        const frase = boton(f, '{dias_daily} ↵ Horario')!;
        expect(frase.disabled).toBeTrue();
        expect(texto(f)).toContain('primero haz clic en las observaciones');

        raiz.querySelector<HTMLTextAreaElement>('textarea[aria-label="Actividad de la semana 1: observaciones"]')!.dispatchEvent(new Event('focus'));
        f.detectChanges();
        expect(texto(f)).toContain('Frases para las observaciones de la actividad 1:');
        frase.click();
        f.detectChanges();
        expect(raiz.querySelector<HTMLTextAreaElement>('textarea[aria-label="Actividad de la semana 1: observaciones"]')!.value)
            .toBe('Se entregó prototipo\n{dias_daily}\nHorario');

        boton(f, 'Nota (demo)')!.click();
        f.detectChanges();
        expect(raiz.querySelector<HTMLTextAreaElement>('#av-nota')!.value).toBe('Hola\nNota (demo)');
    });

    it('el jefe no ve botones de frases', () => {
        const f = crear(ROL.JEFE, { ...CON_ACTIVIDADES, ind_editable: false });
        expect((f.nativeElement as HTMLElement).querySelector('.avance-frase')).toBeNull();
    });

    it('el jefe ve las actividades y casos sin poder editarlos', () => {
        const f = crear(ROL.JEFE, { ...CON_ACTIVIDADES, ind_editable: false, sugerencias_tareas: undefined });
        const raiz = f.nativeElement as HTMLElement;
        expect(raiz.querySelector<HTMLInputElement>('input[aria-label="Actividad de la semana 1: descripción"]')!.value).toBe('UX (demo)');
        expect(raiz.querySelector('fieldset')!.disabled).toBeTrue();
        expect(texto(f)).toContain('Área TFS (demo)');
    });

    it('el modelo acepta coma decimal y manda null en el avance de lo calculado', () => {
        const form = aFormulario(AVANCE);
        form.actividades[0].avance = '98,5';
        const cuerpo = aCuerpo(form);
        expect(cuerpo.resumen.actividades[0].por_avance).toBe(98.5);
        expect(cuerpo.resumen.actividades[1].por_avance).toBeNull();
    });

    function elegir(f: ComponentFixture<AvanceCaptura>, archivo: File): void {
        const entrada = (f.nativeElement as HTMLElement).querySelector<HTMLInputElement>('#av-excel')!;
        const lista = new DataTransfer();
        lista.items.add(archivo);
        entrada.files = lista.files;
        entrada.dispatchEvent(new Event('change'));
        f.detectChanges();
    }

    it('cargar el Excel reemplaza la tabla con lo que devuelve el micro y muestra su mensaje', () => {
        const f = crear(ROL.OPERATIVO);
        const cargado: AvanceApi = {
            ...AVANCE,
            ejecucion: { ...AVANCE.ejecucion, filas: [...AVANCE.ejecucion.filas, { ...AVANCE.ejecucion.filas[0], nom_fila: 'HU-09 (Excel)' }] },
        };
        api.cargarFormato.and.returnValue(of({ avance: cargado, mensaje: 'Se cargaron 2 fila(s) de la hoja «Resumen por HU» (demo).' }));
        elegir(f, new File(['x'], 'ejecucion.xlsx'));
        expect(api.cargarFormato).toHaveBeenCalledWith(3, jasmine.any(File));
        expect(modal.showDialog).not.toHaveBeenCalled();
        expect(texto(f)).toContain('Se cargaron 2 fila(s)');
        expect((f.nativeElement as HTMLElement).querySelector<HTMLInputElement>('input[aria-label="Renglón 2: nombre"]')!.value).toBe('HU-09 (Excel)');
    });

    it('con cambios sin guardar pide confirmación antes de cargar y carga solo si acepta', () => {
        const f = crear(ROL.OPERATIVO);
        api.cargarFormato.and.returnValue(of({ avance: AVANCE, mensaje: 'Cargado (demo).' }));
        boton(f, 'Agregar renglón')!.click();
        f.detectChanges();
        elegir(f, new File(['x'], 'ejecucion.xlsx'));
        expect(api.cargarFormato).not.toHaveBeenCalled();
        const [modelo, accion] = modal.showDialog.calls.mostRecent().args as unknown as [{ mensajeModel: { mensaje: string } }, (ok: boolean) => void];
        expect(modelo.mensajeModel.mensaje).toContain('«ejecucion.xlsx»');
        accion(false);
        expect(api.cargarFormato).not.toHaveBeenCalled();
        accion(true);
        expect(api.cargarFormato).toHaveBeenCalledTimes(1);
    });

    it('el jefe descarga el formato pero no ve la carga', () => {
        const f = crear(ROL.JEFE, { ...AVANCE, ind_editable: false });
        expect(boton(f, 'Cargar Excel lleno')).toBeUndefined();
        expect((f.nativeElement as HTMLElement).querySelector('#av-excel')).toBeNull();
        api.descargarFormato.and.returnValue(of({ nombre: 'Formato_ejecucion_CP_demo.xlsx', datos: new Blob(['PK']) }));
        spyOn(URL, 'createObjectURL').and.returnValue('blob:demo');
        const clic = spyOn(HTMLAnchorElement.prototype, 'click');
        const descargar = boton(f, 'Descargar formato')!;
        expect(descargar.disabled).toBeFalse();
        descargar.click();
        f.detectChanges();
        expect(api.descargarFormato).toHaveBeenCalledWith(3);
        expect(clic).toHaveBeenCalled();
        expect(texto(f)).toContain('Se descargó «Formato_ejecucion_CP_demo.xlsx»');
    });
});
