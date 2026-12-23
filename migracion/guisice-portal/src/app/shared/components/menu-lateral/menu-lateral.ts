import { AfterViewInit, Component, computed, ElementRef, HostListener, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { ModalDialogService } from '../modal-dialog/modal-dialog.service';
import { MODAL_DIALOG_CERRAR_SESION } from '../../constants/mensajes-dialog';
import { RUTA } from '../../constants/rutas';
import { LoginService } from '../../../features/public/login/login.service';
import { NavegacionService } from '../../../core/navegacion/navegacion.service';
import { PerfilService } from '../../../core/auth/perfil.service';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { ModoAutenticacionService } from '../../../core/auth/modo-autenticacion.service';
import { ROL } from '../../constants/roles';

interface OpcionMenu {
  id: string;
  titulo: string;
  descripcion?: string;
  /** Trazos (atributo "d" de un <path>) del icono, sobre un viewBox de 24x24. */
  trazos: string[];
  /** Si se indica, la opción solo aparece con alguno de estos roles (la ruta tiene su guard). */
  roles?: string[];
}

const LLAVE_EXPANDIDO = 'menu-lateral-expandido';

/** Menu lateral fijo: solo iconos y, al abrirlo con el boton de arriba, tambien los titulos. */
@Component({
  selector: 'app-menu-lateral',
  imports: [],
  templateUrl: './menu-lateral.html',
  styleUrl: './menu-lateral.css',
})
export class MenuLateral implements AfterViewInit {

  private readonly elementRef = inject(ElementRef<HTMLElement>);
  private readonly router = inject(Router);
  private readonly modalDialogService = inject(ModalDialogService);
  private readonly loginService = inject(LoginService);
  private readonly navegacion = inject(NavegacionService);
  private readonly perfilService = inject(PerfilService);
  private readonly sesion = inject(SesionService);
  private readonly modoService = inject(ModoAutenticacionService);

  /** Servidor del equipo: la contraseña es de SICE y se cambia aquí. */
  protected isLocal = computed(() => this.modoService.isLocal());
  // Tras recargar la página el modo no se ha pedido (lo pide el login): se pide aquí. Se pide una sola vez.
  private readonly cargaModo = this.modoService.cargar().subscribe();

  protected expandido = signal(this.leerPreferencia());

  /**
   * Alto del menu: lo que se ve de la pantalla debajo de los headers. Con la pagina arriba el
   * menu empieza lejos del borde superior, y con el alto completo su parte de abajo (cerrar
   * sesion) quedaria fuera de la pantalla.
   */
  protected alto = signal(window.innerHeight);

  /** Texto que se muestra junto al icono sobre el que esta el mouse; solo con el menu cerrado. */
  protected tooltip = signal<{ texto: string; top: number } | null>(null);
  protected opcionActiva = this.navegacion.seccionActiva;

  /**
   * Las secciones del menu. El `id` tiene que coincidir con el `path` de `private.routes.ts`,
   * porque de ahi sale la seccion activa: `NavegacionService` la lee de la URL.
   */
  private readonly todasLasOpciones: OpcionMenu[] = [
    {
      id: RUTA.PRIVADO.PROYECTOS,
      titulo: 'Proyectos',
      descripcion: 'Proyectos de pruebas y destinatarios',
      trazos: ['M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z'],
    },
    {
      id: RUTA.PRIVADO.EQUIPO,
      titulo: 'Equipo',
      descripcion: 'Avance, alertas de estatus y hallazgos abiertos',
      trazos: ['M4 20V10', 'M10 20V4', 'M16 20v-7', 'M22 20H2'],
    },
    {
      id: RUTA.PRIVADO.CUENTAS,
      titulo: 'Cuentas',
      descripcion: 'Quién entra a SICE y con qué rol',
      trazos: ['M16 19v-1a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v1', 'M9 10a3 3 0 1 0 0-6 3 3 0 0 0 0 6', 'M22 19v-1a4 4 0 0 0-3-3.87', 'M16 4.13a3 3 0 0 1 0 5.74'],
      roles: [ROL.JEFE],
    },
    {
      id: RUTA.PRIVADO.FRASES,
      titulo: 'Frases',
      descripcion: 'Frases sugeridas al capturar el avance',
      trazos: ['M4 6h16', 'M4 12h10', 'M4 18h13'],
      roles: [ROL.JEFE],
    },
    {
      id: RUTA.PRIVADO.PLANTILLAS,
      titulo: 'Plantillas',
      descripcion: 'Textos del correo que el equipo llena de un clic',
      trazos: ['M4 4h16v16H4z', 'M8 9h8', 'M8 13h8', 'M8 17h5'],
      roles: [ROL.JEFE],
    },
    {
      id: RUTA.PRIVADO.MI_CONEXION,
      titulo: 'Mi conexión',
      descripcion: 'Tu contraseña del Instituto para TFS y el correo',
      trazos: ['M7 11V7a5 5 0 0 1 10 0v4', 'M5 11h14v10H5z', 'M12 15v2'],
    },
  ];

  /** El rol no cambia durante la sesión. */
  protected readonly opciones: OpcionMenu[] = this.todasLasOpciones.filter(o => !o.roles || this.sesion.tieneRol(...o.roles));

  /** Encabezado del menu con el usuario autenticado. */
  protected encabezado = computed(() => {
    const perfil = this.perfilService.perfil();
    return {
      perfil: perfil?.rol || 'Perfil',
      cobertura: perfil?.nombre || '',
    };
  });

  ngAfterViewInit(): void {
    this.calcularAlto();
  }

  @HostListener('window:scroll')
  @HostListener('window:resize')
  protected calcularAlto(): void {
    const inicioMenu = (this.elementRef.nativeElement as HTMLElement).getBoundingClientRect().top;
    this.alto.set(window.innerHeight - Math.max(0, inicioMenu));
  }

  protected mostrarTooltip(evento: Event, texto: string): void {
    if (this.expandido())
      return;

    const caja = (evento.currentTarget as HTMLElement).getBoundingClientRect();
    this.tooltip.set({ texto, top: caja.top + caja.height / 2 });
  }

  protected ocultarTooltip(): void {
    this.tooltip.set(null);
  }

  protected alternar(): void {
    this.ocultarTooltip();
    this.expandido.update(expandido => !expandido);

    try {
      localStorage.setItem(LLAVE_EXPANDIDO, String(this.expandido()));
    } catch { /* sin almacenamiento el menu simplemente no recuerda su estado */ }
  }

  protected seleccionarOpcion(id: string): void {
    this.ocultarTooltip();
    this.navegacion.ir(id);
  }

  protected cambiarContrasena(): void {
    void this.router.navigate(['/', RUTA.CAMBIAR_CONTRASENA]);
  }

  protected cerrarSesion(): void {
    this.ocultarTooltip();
    this.modalDialogService.showDialog(MODAL_DIALOG_CERRAR_SESION, (isConfirmado: boolean) => {
      if (isConfirmado)
        this.loginService.cerrarSesion().subscribe(() => this.router.navigate([RUTA.LOGIN]));
    });
  }

  /**
   * `localStorage` aqui es legitimo y el guardrail no lo bloquea: es una preferencia de vista,
   * no la sesion. La sesion solo se lee con `SesionService`.
   */
  private leerPreferencia(): boolean {
    try {
      return localStorage.getItem(LLAVE_EXPANDIDO) === 'true';
    } catch {
      return false;
    }
  }

}
