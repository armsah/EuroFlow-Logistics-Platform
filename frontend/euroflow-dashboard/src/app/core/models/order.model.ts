export type OrderStatus =
  | 'CREATED'
  | 'INVENTORY_RESERVED'
  | 'INVENTORY_REJECTED'
  | 'SHIPMENT_CREATED'
  | 'SHIPPED'
  | 'DELIVERED'
  | 'CANCELLED';

export interface Order {
  readonly id: string;
  readonly customerReference: string;
  readonly sku: string | null;
  readonly quantity: number | null;
  readonly status: OrderStatus;
  readonly createdAt: string;
}

export interface CreateOrderRequest {
  readonly customerReference: string;
  readonly sku: string;
  readonly quantity: number;
}

export const ORDER_STATUS_LABELS:
  Readonly<Record<OrderStatus, string>> = {
    CREATED: 'Created',
    INVENTORY_RESERVED: 'Inventory Reserved',
    INVENTORY_REJECTED: 'Inventory Rejected',
    SHIPMENT_CREATED: 'Shipment Created',
    SHIPPED: 'Shipped',
    DELIVERED: 'Delivered',
    CANCELLED: 'Cancelled'
  };
