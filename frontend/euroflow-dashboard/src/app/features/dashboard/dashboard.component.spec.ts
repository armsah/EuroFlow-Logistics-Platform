import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { of, Subject, throwError } from 'rxjs';

import {
  beforeEach,
  describe,
  expect,
  it,
  vi
} from 'vitest';

import { DashboardComponent } from './dashboard.component';
import { OrderApiService } from '../../core/services/order-api.service';
import { InventoryApiService } from '../../core/services/inventory-api.service';
import { ShipmentApiService } from '../../core/services/shipment-api.service';
import { AuthService } from '../../core/auth/auth.service';
import { Permissions } from '../../core/auth/auth.permissions';

describe('DashboardComponent', () => {
  let fixture: ComponentFixture<DashboardComponent>;

  const ordersApi = {
    getOrders: vi.fn()
  };

  const inventoryApi = {
    getItems: vi.fn()
  };

  const shipmentsApi = {
    getShipments: vi.fn()
  };

  const auth = {
    isAuthenticated: vi.fn(),
    requestPermission: vi.fn(),
    login: vi.fn()
  };

  beforeEach(async () => {
    vi.resetAllMocks();

    ordersApi.getOrders.mockReturnValue(of([{}, {}]));
    inventoryApi.getItems.mockReturnValue(of([{}, {}, {}]));
    shipmentsApi.getShipments.mockReturnValue(of([{}]));

    auth.isAuthenticated.mockReturnValue(true);
    auth.requestPermission.mockResolvedValue(undefined);
    auth.login.mockResolvedValue(undefined);

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        { provide: OrderApiService, useValue: ordersApi },
        { provide: InventoryApiService, useValue: inventoryApi },
        { provide: ShipmentApiService, useValue: shipmentsApi },
        { provide: AuthService, useValue: auth }
      ]
    }).compileComponents();
  });

  function render(): HTMLElement {
    fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  function click(label: string): void {
    const element = fixture.nativeElement as HTMLElement;

    const button = Array.from(
      element.querySelectorAll<HTMLButtonElement>('button')
    ).find(item => item.textContent?.trim() === label);

    if (!button) {
      throw new Error(`Button not found: ${label}`);
    }

    button.click();
    fixture.detectChanges();
  }

  it('creates the dashboard', () => {
    render();
    expect(fixture.componentInstance).toBeTruthy();
  });

  it('renders the dashboard heading', () => {
    expect(render().querySelector('h1')?.textContent)
      .toContain('Operations Dashboard');
  });

  it('renders three logistics modules', () => {
    expect(render().querySelectorAll('.module-card'))
      .toHaveLength(3);
  });

  it('renders four workflow stages', () => {
    expect(render().querySelectorAll('.workflow-step'))
      .toHaveLength(4);
  });

  it('loads all three operational services', () => {
    render();

    expect(ordersApi.getOrders).toHaveBeenCalledOnce();
    expect(inventoryApi.getItems).toHaveBeenCalledOnce();
    expect(shipmentsApi.getShipments).toHaveBeenCalledOnce();
  });

  it('renders operational record counts', () => {
    const values = Array.from(
      render().querySelectorAll('.metric-value')
    ).map(element => element.textContent?.trim());

    expect(values).toEqual(['2', '3', '1']);
  });

  it('renders zero for successfully loaded empty collections', () => {
    ordersApi.getOrders.mockReturnValue(of([]));

    expect(render().querySelector('.metric-value')?.textContent)
      .toBe('0');
  });

  it('renders loading state', () => {
    ordersApi.getOrders.mockReturnValue(new Subject());

    expect(render().textContent)
      .toContain('Loading operational data');
  });

  it('isolates individual service failures', () => {
    ordersApi.getOrders.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 503 }))
    );

    const element = render();

    expect(element.querySelectorAll('.metric-value'))
      .toHaveLength(2);

    expect(element.textContent)
      .toContain('The service could not complete the request');
  });

  it('handles unauthorized access', () => {
    ordersApi.getOrders.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    expect(render().textContent).toContain('Renew access');
  });

  it('does not request authentication renewal for forbidden access', () => {
    ordersApi.getOrders.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 403 }))
    );

    const element = render();

    expect(element.textContent).toContain('do not have permission');
    expect(element.textContent).not.toContain('Renew access');
  });

  it('refreshes all operational services', () => {
    render();
    click('Refresh dashboard');

    expect(ordersApi.getOrders).toHaveBeenCalledTimes(2);
    expect(inventoryApi.getItems).toHaveBeenCalledTimes(2);
    expect(shipmentsApi.getShipments).toHaveBeenCalledTimes(2);
  });

  it('disables refresh while a request is pending', () => {
    ordersApi.getOrders.mockReturnValue(new Subject());

    const button = render()
      .querySelector<HTMLButtonElement>('.refresh-button');

    expect(button?.disabled).toBe(true);
  });

  it('requests the correct delegated permission', async () => {
    ordersApi.getOrders.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    render();
    click('Renew access');

    await fixture.whenStable();

    expect(auth.requestPermission)
      .toHaveBeenCalledWith(Permissions.OrdersRead);
  });

  it('initiates login when no account is available', async () => {
    auth.isAuthenticated.mockReturnValue(false);

    ordersApi.getOrders.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    render();
    click('Renew access');

    await fixture.whenStable();

    expect(auth.login).toHaveBeenCalledOnce();
    expect(auth.requestPermission).not.toHaveBeenCalled();
  });

  it('handles authentication renewal failure', async () => {
    auth.requestPermission.mockRejectedValue(
      new Error('Authentication failed')
    );

    ordersApi.getOrders.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    render();
    click('Renew access');

    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .toContain('Authentication renewal failed');
  });
});
