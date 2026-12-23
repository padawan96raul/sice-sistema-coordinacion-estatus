import { Pipe, PipeTransform } from '@angular/core';

@Pipe({
  name: 'FechaCorta'
})
export class FechaCortaPipe implements PipeTransform {

  transform(value: Date | undefined): string {
    if (value instanceof Date) {
      const fechaCorta = value.toLocaleDateString('es-mx', { day: '2-digit', month: '2-digit', year: 'numeric' });
      return fechaCorta;
    }
    else
      return '';
  }

}