import { Directive, ElementRef, HostListener, inject, input, OnInit } from "@angular/core";
import { NgControl } from "@angular/forms";

@Directive({
  selector: '[estiloControlInvalido]'
})
export class EstiloControlInvalidoDirective implements OnInit {

  estiloControlInvalido = input(''); //Clases a aplicar si el control es inválido. Se deben agregar las clases separadas por espacios.

  private elemento = inject(ElementRef); //Referencia al elemento HTML que tiene la directiva como atributo
  private control = inject(NgControl); //Referencia al control del formulario asociado al elemento HTML

  ngOnInit(): void {
    //Cuando se resetee el formulario
    this.control.control?.valueChanges.subscribe(value => {
      if(value === null){        
        this.onChangeOrFocusOut();
      }
    });
  }

  @HostListener('input')
  @HostListener('focusout')
  onChangeOrFocusOut() {
    let clases = this.estiloControlInvalido().split(' ');
    if (this.control.invalid) {
      clases.forEach(clase => {
        this.elemento.nativeElement.classList.add(clase);
      });
    }
    else {
      clases.forEach(clase => {
        this.elemento.nativeElement.classList.remove(clase);
      });
    }
  }

}
