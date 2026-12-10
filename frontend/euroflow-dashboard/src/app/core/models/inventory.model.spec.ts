import { describe, expect, it } from 'vitest';

import {
  InventoryItem,
  resolveStockStatus,
  calculateReservationPercentage
} from './inventory.model';

describe('Inventory domain models', () => {
  const item: InventoryItem = {
    id: 'inventory-001',
    sku: 'SKU-001',
    totalQuantity: 100,
    reservedQuantity: 25,
    availableQuantity: 75,
    createdAt: '2026-01-01T10:00:00Z',
    version: 0
  };

  it.each([
    [0, 'OUT_OF_STOCK'],
    [-1, 'OUT_OF_STOCK'],
    [1, 'LOW_STOCK'],
    [5, 'LOW_STOCK'],
    [10, 'LOW_STOCK'],
    [11, 'AVAILABLE'],
    [100, 'AVAILABLE']
  ])('classifies quantity %s', (quantity, status) => {
    expect(resolveStockStatus(quantity)).toBe(status);
  });

  it('calculates reservation utilization', () => {
    expect(calculateReservationPercentage(item)).toBe(25);
  });

  it('handles empty inventory', () => {
    expect(calculateReservationPercentage({
      ...item,
      totalQuantity: 0,
      reservedQuantity: 0
    })).toBe(0);
  });

  it('handles fully reserved inventory', () => {
    expect(calculateReservationPercentage({
      ...item,
      reservedQuantity: 100
    })).toBe(100);
  });

  it('rounds fractional percentages', () => {
    expect(calculateReservationPercentage({
      ...item,
      totalQuantity: 3,
      reservedQuantity: 1
    })).toBe(33);
  });

  it('clamps excessive percentages', () => {
    expect(calculateReservationPercentage({
      ...item,
      reservedQuantity: 150
    })).toBe(100);
  });

  it('clamps negative percentages', () => {
    expect(calculateReservationPercentage({
      ...item,
      reservedQuantity: -10
    })).toBe(0);
  });
});
