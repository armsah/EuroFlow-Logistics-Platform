export const SHIPMENT_STATUSES = [
  'CREATED',
  'READY_FOR_DISPATCH',
  'IN_TRANSIT',
  'OUT_FOR_DELIVERY',
  'DELIVERED',
  'DELIVERY_FAILED',
  'CANCELLED'
] as const;

export type ShipmentStatus = typeof SHIPMENT_STATUSES[number];

export const SHIPMENT_ACTIONS = [
  'PREPARE',
  'DISPATCH',
  'OUT_FOR_DELIVERY',
  'DELIVER',
  'FAIL_DELIVERY',
  'RETRY_DELIVERY',
  'CANCEL'
] as const;

export type ShipmentAction = typeof SHIPMENT_ACTIONS[number];

export interface Shipment {
  readonly id: string;
  readonly orderId: string;
  readonly trackingNumber: string;
  readonly status: ShipmentStatus;
  readonly createdAt: string;
  readonly version: number;
}

export interface ShipmentActionRequest {
  readonly action: ShipmentAction;
}

export const SHIPMENT_TRANSITIONS:
  Readonly<Record<ShipmentStatus, readonly ShipmentAction[]>> = {
    CREATED: ['PREPARE', 'CANCEL'],
    READY_FOR_DISPATCH: ['DISPATCH', 'CANCEL'],
    IN_TRANSIT: ['OUT_FOR_DELIVERY'],
    OUT_FOR_DELIVERY: ['DELIVER', 'FAIL_DELIVERY'],
    DELIVERED: [],
    DELIVERY_FAILED: ['RETRY_DELIVERY'],
    CANCELLED: []
  };

export const SHIPMENT_STATUS_LABELS:
  Readonly<Record<ShipmentStatus, string>> = {
    CREATED: 'Created',
    READY_FOR_DISPATCH: 'Ready for dispatch',
    IN_TRANSIT: 'In transit',
    OUT_FOR_DELIVERY: 'Out for delivery',
    DELIVERED: 'Delivered',
    DELIVERY_FAILED: 'Delivery failed',
    CANCELLED: 'Cancelled'
  };

export const SHIPMENT_ACTION_LABELS:
  Readonly<Record<ShipmentAction, string>> = {
    PREPARE: 'Prepare for dispatch',
    DISPATCH: 'Dispatch shipment',
    OUT_FOR_DELIVERY: 'Mark out for delivery',
    DELIVER: 'Confirm delivery',
    FAIL_DELIVERY: 'Report delivery failure',
    RETRY_DELIVERY: 'Retry delivery',
    CANCEL: 'Cancel shipment'
  };

export function getAvailableShipmentActions(
  status: ShipmentStatus
): readonly ShipmentAction[] {
  return SHIPMENT_TRANSITIONS[status] ?? [];
}

export function isTerminalShipmentStatus(
  status: ShipmentStatus
): boolean {
  return status === 'DELIVERED' || status === 'CANCELLED';
}

export function isShipmentActionAllowed(
  status: ShipmentStatus,
  action: ShipmentAction
): boolean {
  return getAvailableShipmentActions(status).includes(action);
}

export function isValidShipmentIdentifier(value: string): boolean {
  return /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
    .test(value.trim());
}
