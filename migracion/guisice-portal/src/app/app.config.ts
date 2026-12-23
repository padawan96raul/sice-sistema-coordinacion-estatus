import { ApplicationConfig, provideBrowserGlobalErrorListeners, provideZonelessChangeDetection } from '@angular/core';
import { provideRouter, withViewTransitions } from '@angular/router';
import { routes } from './app.routes';
import { AlertaService } from './shared/components/alerta/alerta.service';
import { SpinnerService } from './shared/components/spinner/spinner.service';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { generalInterceptor } from './core/interceptor/general.interceptor';
import { ModalDialogService } from './shared/components/modal-dialog/modal-dialog.service';
import { providePrimeNG } from 'primeng/config';
import { primeng_es } from './shared/styles/primeng/es';
import Aura from '@primeuix/themes/aura';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideZonelessChangeDetection(),
    provideRouter(routes, withViewTransitions()),
    provideHttpClient(withInterceptors([generalInterceptor])),
    providePrimeNG({
      theme: { preset: Aura, options: { darkModeSelector: false } },
      translation: primeng_es
    }),
    AlertaService,
    SpinnerService,
    ModalDialogService,
  ]
};
