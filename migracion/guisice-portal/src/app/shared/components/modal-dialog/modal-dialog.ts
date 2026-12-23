import { Component, inject, OnInit, signal } from '@angular/core';
import { ModalDialogModel, TIPO_MODAL } from './modal-dialog.model';
import { ModalDialogService } from './modal-dialog.service';

@Component({
   selector: 'app-modal-dialog',
   imports: [],
   templateUrl: './modal-dialog.html',
   styleUrl: './modal-dialog.css',
})
export class ModalDialog implements OnInit {

   modalDialogModel = signal<ModalDialogModel | undefined>(undefined);
   TIPO_MODAL = TIPO_MODAL;

   private modalDialogService = inject(ModalDialogService);

   ngOnInit(): void {
      this.modalDialogService._listener.subscribe(modal => {
         this.modalDialogModel.set(modal);
      });
   }

}
