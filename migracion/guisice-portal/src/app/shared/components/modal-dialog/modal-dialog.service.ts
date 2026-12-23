import { inject, Injectable } from '@angular/core';
import { DomSanitizer } from '@angular/platform-browser';
import { Observable, Subject } from 'rxjs';
import { ModalDialogModel } from './modal-dialog.model';

@Injectable({
   providedIn: 'root'
})
export class ModalDialogService {

   private listener$: Subject<ModalDialogModel | undefined>;

   private sanitizer = inject(DomSanitizer);

   constructor() {
      this.listener$ = new Subject<ModalDialogModel | undefined>();
   }

   get _listener(): Observable<ModalDialogModel | undefined> {
      return this.listener$.asObservable();
   }

   showDialog(modalDialogModel: ModalDialogModel, callbackFunction?: Function) {

      modalDialogModel.funcionConfirmar = () => {
         this.efectoOcultarDialog();
         if (callbackFunction)
            callbackFunction(true);
      };
      
      modalDialogModel.funcionRechazar = () => {
         this.efectoOcultarDialog();
         if (callbackFunction)
            callbackFunction(false);
      };

      this.listener$.next(modalDialogModel);

      this.efectoMostrarDialog();

   }

   efectoMostrarDialog(): void {
      setTimeout(() => {
         document.getElementById('modal')?.classList.add('show');
         document.getElementById('modal')?.classList.remove('z-n1');
      }, 100);
   }

   efectoOcultarDialog(): void {
      document.getElementById('modal')?.classList.remove('show');

      setTimeout(() => {
         document.getElementById('modal')?.classList.add('z-n1');
         this.listener$.next(undefined);
      }, 100);
   }

}
