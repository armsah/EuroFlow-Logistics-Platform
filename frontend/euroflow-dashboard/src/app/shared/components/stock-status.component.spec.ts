import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';

import { StockStatusComponent } from './stock-status.component';

describe('StockStatusComponent', () => {
  it.each([
    [100, 'Available', 'available'],
    [11, 'Available', 'available'],
    [10, 'Low stock', 'low'],
    [1, 'Low stock', 'low'],
    [0, 'Out of stock', 'unavailable']
  ])(
    'renders stock quantity %s',
    (quantity, label, category) => {
      const fixture = TestBed.createComponent(
        StockStatusComponent
      );

      fixture.componentRef.setInput(
        'availableQuantity',
        quantity
      );

      fixture.detectChanges();

      expect(fixture.nativeElement.textContent)
        .toContain(label);

      expect(
        fixture.nativeElement.querySelector(`.${category}`)
      ).toBeTruthy();
    }
  );
});
