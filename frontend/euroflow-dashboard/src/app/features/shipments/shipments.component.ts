import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'app-shipments',
  standalone: true,
  templateUrl: './shipments.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ShipmentsComponent {}
