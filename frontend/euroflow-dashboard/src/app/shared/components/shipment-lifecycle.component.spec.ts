import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';

import {
  ShipmentLifecycleComponent
} from './shipment-lifecycle.component';

import {
  ShipmentStatus
} from '../../core/models/shipment.model';

describe('ShipmentLifecycleComponent', () => {
  function render(status: ShipmentStatus): HTMLElement {
    const fixture = TestBed.createComponent(
      ShipmentLifecycleComponent
    );

    fixture.componentRef.setInput('status', status);
    fixture.detectChanges();

    return fixture.nativeElement as HTMLElement;
  }

  it('renders five lifecycle stages', () => {
    expect(render('CREATED').querySelectorAll('li'))
      .toHaveLength(5);
  });

  it('identifies the initial lifecycle stage', () => {
    expect(render('CREATED').querySelectorAll('.current'))
      .toHaveLength(1);
  });

  it('marks completed stages for in-transit shipments', () => {
    expect(render('IN_TRANSIT').querySelectorAll('.completed'))
      .toHaveLength(2);
  });

  it('marks completed stages for delivered shipments', () => {
    expect(render('DELIVERED').querySelectorAll('.completed'))
      .toHaveLength(4);
  });

  it('provides an accessible current-stage indicator', () => {
    expect(
      render('IN_TRANSIT').querySelector('[aria-current="step"]')
    ).not.toBeNull();
  });

  it('displays delivery failure information', () => {
    expect(render('DELIVERY_FAILED').textContent)
      .toContain('Delivery failed');
  });

  it('displays cancellation information', () => {
    expect(render('CANCELLED').textContent)
      .toContain('Shipment cancelled');
  });

  it('does not identify an active stage after cancellation', () => {
    expect(render('CANCELLED').querySelectorAll('.current'))
      .toHaveLength(0);
  });
});
