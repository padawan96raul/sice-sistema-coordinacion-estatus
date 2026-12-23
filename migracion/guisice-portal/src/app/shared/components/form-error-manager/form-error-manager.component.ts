
import { ChangeDetectionStrategy, ChangeDetectorRef, Component, Input } from '@angular/core';
import { AbstractControl } from '@angular/forms';

@Component({
	selector: 'app-form-error-manager',
	standalone: true,
	imports: [],
	templateUrl: './form-error-manager.component.html',
	styleUrl: './form-error-manager.component.scss',
	changeDetection: ChangeDetectionStrategy.Default,
})
export class FormErrorManagerComponent {

	readonly msgRequerido = 'Información requerida';

	readonly msgEstructuraCorreo = 'El campo no cumple la estructura de correo';

	readonly msgEstructuraCURP = 'El campo no cumple la estructura de CURP';

	@Input() control!: AbstractControl | null;

	get errorKey(): string | null {
		return this.control && this.control.errors ? Object.keys(this.control.errors)[0] : null;
	}
}
