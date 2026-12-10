import { TestBed } from '@angular/core/testing';

import {
  describe,
  expect,
  it
} from 'vitest';

import { OrderStatusComponent } from './order-status.component';

import {
  OrderStatus,
  ORDER_STATUS_LABELS
} from '../../core/models/order.model';

describe('OrderStatusComponent', () => {
  it.each(
    Object.keys(ORDER_STATUS_LABELS) as OrderStatus[]
  )('renders status %s', status => {
    const fixture = TestBed.createComponent(
      OrderStatusComponent
    );

    fixture.componentRef.setInput('status', status);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .toContain(ORDER_STATUS_LABELS[status]);
  });

  it.each([
    ['DELIVERED', 'success'],
    ['CREATED', 'warning'],
    ['INVENTORY_REJECTED', 'danger'],
    ['CANCELLED', 'danger'],
    ['SHIPPED', 'progress']
  ])('applies status styling for %s', (status, category) => {
    const fixture = TestBed.createComponent(
      OrderStatusComponent
    );

    fixture.componentRef.setInput('status', status);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelector(`.${category}`)
    ).toBeTruthy();
  });
});
