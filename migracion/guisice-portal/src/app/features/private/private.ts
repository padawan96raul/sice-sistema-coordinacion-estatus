import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { RUTA } from '../../shared/constants/rutas';
import { MiConexionService } from './mi-conexion/mi-conexion.service';

/**
 * Lo privado: avisa en todas las pantallas cuando hay que capturar o actualizar la contraseña del Instituto (sin capturar,
 * rechazada por TFS o el correo, o de hace 30 días o más). Se vuelve a preguntar en cada navegación porque TFS o el correo la
 * pueden rechazar en cualquier momento, también en el envío programado.
 */
@Component({
    selector: 'app-private',
    imports: [RouterOutlet, RouterLink],
    templateUrl: './private.html',
    styleUrl: './private.css',
})
export class Private implements OnInit {
    private readonly router = inject(Router);
    private readonly destroy = inject(DestroyRef);
    protected readonly conexion = inject(MiConexionService);
    protected readonly rutaConexion = ['/', RUTA.PRIVADO.RAIZ, RUTA.PRIVADO.MI_CONEXION];

    ngOnInit(): void {
        this.revisar();
        this.router.events.pipe(filter(e => e instanceof NavigationEnd), takeUntilDestroyed(this.destroy)).subscribe(() => this.revisar());
    }

    protected isEnMiConexion(): boolean {
        return this.router.url.endsWith('/' + RUTA.PRIVADO.MI_CONEXION);
    }

    private revisar(): void {
        // Sin aviso si falla: la pantalla que se está viendo no depende de esto.
        this.conexion.consultar().subscribe({ error: () => undefined });
    }
}
