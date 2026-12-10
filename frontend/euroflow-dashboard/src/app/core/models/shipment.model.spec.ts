import { describe, expect, it } from 'vitest';

import {
  getAvailableShipmentActions,
  isShipmentActionAllowed,
  isTerminalShipmentStatus,
  isValidShipmentIdentifier,
  SHIPMENT_STATUSES,
  SHIPMENT_STATUS_LABELS
} from './shipment.model';

describe('Shipment model', () => {
  it('defines seven lifecycle statuses', () => {
    expect(SHIPMENT_STATUSES).toHaveLength(7);
  });

  it('provides labels for every status', () => {
    for (const status of SHIPMENT_STATUSES) {
      expect(SHIPMENT_STATUS_LABELS[status]).toBeTruthy();
    }
  });

  it('allows preparation and cancellation when created', () => {
    expect(getAvailableShipmentActions('CREATED'))
      .toEqual(['PREPARE', 'CANCEL']);
  });

  it('allows dispatch and cancellation when prepared', () => {
    expect(getAvailableShipmentActions('READY_FOR_DISPATCH'))
      .toEqual(['DISPATCH', 'CANCEL']);
  });

  it('allows out-for-delivery transition in transit', () => {
    expect(getAvailableShipmentActions('IN_TRANSIT'))
      .toEqual(['OUT_FOR_DELIVERY']);
  });

  it('allows delivery or failure when out for delivery', () => {
    expect(getAvailableShipmentActions('OUT_FOR_DELIVERY'))
      .toEqual(['DELIVER', 'FAIL_DELIVERY']);
  });

  it('allows retry after delivery failure', () => {
    expect(getAvailableShipmentActions('DELIVERY_FAILED'))
      .toEqual(['RETRY_DELIVERY']);
  });

  it('disallows actions after delivery', () => {
    expect(getAvailableShipmentActions('DELIVERED')).toEqual([]);
  });

  it('disallows actions after cancellation', () => {
    expect(getAvailableShipmentActions('CANCELLED')).toEqual([]);
  });

  it('rejects invalid lifecycle transitions', () => {
    expect(isShipmentActionAllowed('CREATED', 'DELIVER')).toBe(false);
  });

  it('accepts valid lifecycle transitions', () => {
    expect(isShipmentActionAllowed('CREATED', 'PREPARE')).toBe(true);
  });

  it('recognizes delivered shipments as terminal', () => {
    expect(isTerminalShipmentStatus('DELIVERED')).toBe(true);
  });

  it('recognizes cancelled shipments as terminal', () => {
    expect(isTerminalShipmentStatus('CANCELLED')).toBe(true);
  });

  it('does not classify delivery failure as terminal', () => {
    expect(isTerminalShipmentStatus('DELIVERY_FAILED')).toBe(false);
  });

  it('accepts valid UUIDs', () => {
    expect(isValidShipmentIdentifier(
      '12345678-1234-1234-1234-123456789abc'
    )).toBe(true);
  });

  it('rejects invalid UUIDs', () => {
    expect(isValidShipmentIdentifier('invalid')).toBe(false);
  });

  it('rejects empty identifiers', () => {
    expect(isValidShipmentIdentifier('')).toBe(false);
  });
});
