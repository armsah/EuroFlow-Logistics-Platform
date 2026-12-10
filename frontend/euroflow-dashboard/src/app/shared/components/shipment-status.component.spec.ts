import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';

import { ShipmentStatusComponent } from './shipment-status.component';

import {
  SHIPMENT_STATUSES,
  SHIPMENT_STATUS_LABELS
} from '../../core/models/shipment.model';

describe('ShipmentStatusComponent', () => {
  for (const status of SHIPMENT_STATUSES) {
    it(`renders ${status}`, () => {
      const fixture = TestBed.createComponent(
        ShipmentStatusComponent
      );

      fixture.componentRef.setInput('status', status);
      fixture.detectChanges();

      const element = fixture.nativeElement as HTMLElement;

      expect(element.textContent)
        .toContain(SHIPMENT_STATUS_LABELS[status]);
    });
  }

  it('highlights delivered shipments', () => {
    const fixture = TestBed.createComponent(
      ShipmentStatusComponent
    );

    fixture.componentRef.setInput('status', 'DELIVERED');
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('.success')).not.toBeNull();
  });

  it('highlights failed deliveries', () => {
    const fixture = TestBed.createComponent(
      ShipmentStatusComponent
    );

    fixture.componentRef.setInput('status', 'DELIVERY_FAILED');
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('.danger')).not.toBeNull();
  });
});
