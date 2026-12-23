import { Component, computed, ElementRef, HostListener, inject, OnInit, signal } from '@angular/core';
import { TitleCasePipe } from '@angular/common';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { PerfilService } from '../../../core/auth/perfil.service';

/**
 * Encabezado con el usuario autenticado y su menu.
 *
 * Los datos salen del perfil que regresa el back (GET /auth/perfil) y, lo que no venga, del
 * propio token. Si tu proyecto acota por delegacion, unidad o almacen, esos campos se agregan
 * a `PerfilApi` y a `JwtToken`, y se pintan aqui.
 */
@Component({
  selector: 'app-header-superior',
  imports: [TitleCasePipe],
  templateUrl: './header-superior.html',
  styleUrl: './header-superior.scss',
})
export class HeaderSuperior implements OnInit {

  private readonly elementRef = inject(ElementRef);
  private readonly sesionService = inject(SesionService);
  private readonly perfilService = inject(PerfilService);

  public readonly pathImg = '/assets/images/';

  protected isVisible = signal(false);

  protected usuario = computed(() => {
    const sesion = this.sesionService.obtenerUsuarioSesion();
    const perfil = this.perfilService.perfil();

    return {
      nombre: perfil?.nombre || sesion?.nombreCompleto || '',
      matricula: sesion?.matricula ?? '',
      rol: perfil?.rol || sesion?.desRol || '',
    };
  });

  ngOnInit(): void {
    this.perfilService.cargar().subscribe();
  }

  @HostListener('document:click', ['$event'])
  onClickFuera(event: MouseEvent) {
    const clickedInside = this.elementRef.nativeElement.contains(event.target);
    if (!clickedInside) {
      this.isVisible.set(false);
    }
  }

  protected showMenu(): void {
    this.isVisible.update(visible => !visible);
  }

}
