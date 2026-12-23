import { Pipe, PipeTransform } from '@angular/core';

@Pipe({
    name: 'FechaLargaHora'
})
export class FechaLargaHoraPipe implements PipeTransform {

    transform(value: Date | undefined): string {
        if (value instanceof Date) {
            let fechaLarga = value.toLocaleDateString('es-MX', {
                weekday: 'long',
                year: 'numeric',
                month: 'long',
                day: '2-digit'
            });
            //Se capitaliza la primera letra de todas las palabras de la fecha larga a excepción de las palabras "de"
            fechaLarga = fechaLarga.split(' ').map(palabra => {
                if(palabra == 'de')
                    return palabra
                
                return palabra.charAt(0).toUpperCase() + palabra.slice(1)
            }).join(' ');
            
            const hora = value.toLocaleTimeString('es-MX', { timeStyle: 'short', hour12: false });

            return fechaLarga + ' ' + hora;
        }
        else
            return '';
    }

}