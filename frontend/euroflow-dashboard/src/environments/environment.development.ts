export const environment = {
  production: false,

  api: {
    orders: '/api/v1/orders',
    inventory: '/api/v1/inventory',
    shipments: '/api/v1/shipments',
  },
} as const;
