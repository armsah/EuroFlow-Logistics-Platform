export interface InventoryItem {
  readonly id: string;
  readonly sku: string;
  readonly totalQuantity: number;
  readonly reservedQuantity: number;
  readonly availableQuantity: number;
  readonly createdAt: string;
  readonly version: number;
}

export interface CreateInventoryItemRequest {
  readonly sku: string;
  readonly initialQuantity: number;
}

export interface ReplenishInventoryRequest {
  readonly sku: string;
  readonly quantity: number;
}

export type StockStatus =
  | 'AVAILABLE'
  | 'LOW_STOCK'
  | 'OUT_OF_STOCK';

export const LOW_STOCK_THRESHOLD = 10;

export function resolveStockStatus(
  availableQuantity: number
): StockStatus {
  if (availableQuantity <= 0) {
    return 'OUT_OF_STOCK';
  }

  if (availableQuantity <= LOW_STOCK_THRESHOLD) {
    return 'LOW_STOCK';
  }

  return 'AVAILABLE';
}

export function calculateReservationPercentage(
  item: InventoryItem
): number {
  if (item.totalQuantity <= 0) {
    return 0;
  }

  return Math.min(
    100,
    Math.max(
      0,
      Math.round(
        item.reservedQuantity / item.totalQuantity * 100
      )
    )
  );
}
