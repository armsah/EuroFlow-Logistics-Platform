import { routes } from './app.routes';

describe('EuroFlow application routes', () => {
  it('should redirect the root path to dashboard', () => {
    const route = routes.find(item => item.path === '');

    expect(route?.redirectTo).toBe('dashboard');
    expect(route?.pathMatch).toBe('full');
  });

  it('should configure all four feature routes', () => {
    const paths = routes.map(route => route.path);

    expect(paths).toContain('dashboard');
    expect(paths).toContain('orders');
    expect(paths).toContain('inventory');
    expect(paths).toContain('shipments');
  });

  it('should lazy-load all feature components', () => {
    const featurePaths = [
      'dashboard',
      'orders',
      'inventory',
      'shipments',
    ];

    for (const path of featurePaths) {
      const route = routes.find(item => item.path === path);

      expect(route?.loadComponent).toBeTypeOf('function');
    }
  });

  it('should configure a fallback route', () => {
    const route = routes.find(item => item.path === '**');

    expect(route?.redirectTo).toBe('dashboard');
  });
});
