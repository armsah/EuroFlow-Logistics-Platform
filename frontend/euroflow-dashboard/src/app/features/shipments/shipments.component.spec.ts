import {
  ComponentFixture,
  TestBed
} from '@angular/core/testing';

import {
  beforeEach,
  describe,
  expect,
  it,
  vi
} from 'vitest';

import { of, throwError } from 'rxjs';
import { HttpErrorResponse } from '@angular/common/http';

import { ShipmentsComponent } from './shipments.component';
import { ShipmentApiService } from '../../core/services/shipment-api.service';
import { Shipment } from '../../core/models/shipment.model';
import { AuthService } from '../../core/auth/auth.service';
import { Permissions } from '../../core/auth/auth.permissions';

describe('ShipmentsComponent', () => {
  let fixture: ComponentFixture<ShipmentsComponent>;

  const shipment: Shipment = {
    id: 'shipment-1',
    orderId: '12345678-1234-1234-1234-123456789abc',
    trackingNumber: 'EF-TEST-001',
    status: 'CREATED',
    createdAt: '2026-01-01T10:00:00Z',
    version: 0
  };

  const auth = {
    isAuthenticated: vi.fn(),
    login: vi.fn(),
    requestPermission: vi.fn()
  };

  const api = {
    getShipments: vi.fn(),
    getShipmentByOrder: vi.fn(),
    getShipmentByTrackingNumber: vi.fn(),
    executeAction: vi.fn()
  };

  function render(): void {
    fixture = TestBed.createComponent(ShipmentsComponent);
    fixture.detectChanges();
  }

  function text(): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  function clickButton(label: string): void {
    const buttons = Array.from(
      (fixture.nativeElement as HTMLElement)
        .querySelectorAll<HTMLButtonElement>('button')
    );

    const button = buttons.find(
      item => item.textContent?.trim() === label
    );

    if (!button) {
      throw new Error(`Button not found: ${label}`);
    }

    button.click();
    fixture.detectChanges();
  }

  beforeEach(async () => {
    vi.resetAllMocks();

    auth.isAuthenticated.mockReturnValue(true);
    auth.login.mockResolvedValue(undefined);
    auth.requestPermission.mockResolvedValue(undefined);

    api.getShipments.mockReturnValue(of([shipment]));

    api.getShipmentByOrder.mockReturnValue(of(shipment));
    api.getShipmentByTrackingNumber.mockReturnValue(of(shipment));

    api.executeAction.mockReturnValue(of({
      ...shipment,
      status: 'READY_FOR_DISPATCH',
      version: 1
    }));

    await TestBed.configureTestingModule({
      imports: [ShipmentsComponent],
      providers: [
        {
          provide: AuthService,
          useValue: auth
        },
        {
          provide: ShipmentApiService,
          useValue: api
        }
      ]
    }).compileComponents();
  });

  it('creates the component', () => {
    render();
    expect(fixture.componentInstance).toBeTruthy();
  });

  it('renders the shipment management heading', () => {
    render();
    expect(text()).toContain('Shipment Management');
  });

  it('loads shipments on initialization', () => {
    render();
    expect(api.getShipments).toHaveBeenCalledOnce();
  });

  it('renders the tracking number', () => {
    render();
    expect(text()).toContain('EF-TEST-001');
  });

  it('renders shipment metrics', () => {
    render();
    expect(text()).toContain('Total loaded shipments');
    expect(text()).toContain('Delivered');
  });

  it('renders the empty state', () => {
    api.getShipments.mockReturnValue(of([]));
    render();

    expect(text()).toContain('No matching shipments found');
  });

  it('handles unauthorized access', () => {
    api.getShipments.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    render();

    expect(text()).toContain('Authentication required');
  });

  it('handles forbidden access', () => {
    api.getShipments.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 403 }))
    );

    render();

    expect(text()).toContain('required shipment permission');
  });

  it('handles unavailable backend services', () => {
    api.getShipments.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 0 }))
    );

    render();

    expect(text()).toContain('Shipment service is unavailable');
  });

  it('refreshes shipment records', () => {
    render();
    clickButton('Refresh shipments');

    expect(api.getShipments).toHaveBeenCalledTimes(2);
  });

  it('displays selected shipment details', () => {
    render();
    clickButton('View details');

    expect(text()).toContain('Shipment Details');
    expect(text()).toContain('Shipment Lifecycle');
  });

  it('displays valid lifecycle actions', () => {
    render();
    clickButton('View details');

    expect(text()).toContain('Prepare for dispatch');
    expect(text()).toContain('Cancel shipment');
  });

  it('executes a valid lifecycle action', () => {
    render();
    clickButton('View details');
    clickButton('Prepare for dispatch');

    expect(api.executeAction).toHaveBeenCalledWith(
      shipment.id,
      'PREPARE'
    );

    expect(text()).toContain('Shipment updated');
  });

  it('handles lifecycle conflicts', () => {
    api.executeAction.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 409 }))
    );

    render();
    clickButton('View details');
    clickButton('Prepare for dispatch');

    expect(text()).toContain('Shipment state conflict');
  });

  it('does not expose actions for delivered shipments', () => {
    api.getShipments.mockReturnValue(of([
      { ...shipment, status: 'DELIVERED' }
    ]));

    render();
    clickButton('View details');

    expect(text()).toContain(
      'No further lifecycle actions are available'
    );
  });

  it('does not submit an empty tracking request', () => {
    render();
    clickButton('Track shipment');

    expect(api.getShipmentByTrackingNumber).not.toHaveBeenCalled();
    expect(api.getShipmentByOrder).not.toHaveBeenCalled();
  });

  function changeInput(selector: string, value: string): void {
    const element = (
      fixture.nativeElement as HTMLElement
    ).querySelector<HTMLInputElement | HTMLSelectElement>(selector);

    if (!element) {
      throw new Error(`Input not found: ${selector}`);
    }

    element.value = value;
    element.dispatchEvent(new Event(
      element.tagName === 'SELECT' ? 'change' : 'input'
    ));

    fixture.detectChanges();
  }

  it('tracks a shipment by tracking number', () => {
    render();

    changeInput(
      'input[formControlName="value"]',
      ' EF-TEST-001 '
    );

    clickButton('Track shipment');

    expect(api.getShipmentByTrackingNumber)
      .toHaveBeenCalledWith('EF-TEST-001');

    expect(text()).toContain('Shipment located successfully');
    expect(text()).toContain('Shipment Details');
  });

  it('tracks a shipment by order UUID', () => {
    render();

    changeInput('select[formControlName="mode"]', 'order');
    changeInput('input[formControlName="value"]', shipment.orderId);

    clickButton('Track shipment');

    expect(api.getShipmentByOrder)
      .toHaveBeenCalledWith(shipment.orderId);
  });

  it('rejects invalid order UUIDs', () => {
    render();

    changeInput('select[formControlName="mode"]', 'order');
    changeInput('input[formControlName="value"]', 'invalid-uuid');

    clickButton('Track shipment');

    expect(api.getShipmentByOrder).not.toHaveBeenCalled();
    expect(text()).toContain('Enter a valid order UUID');
  });

  it('adds newly tracked shipments to the collection', () => {
    api.getShipments.mockReturnValue(of([]));

    render();

    changeInput(
      'input[formControlName="value"]',
      shipment.trackingNumber
    );

    clickButton('Track shipment');

    const rows = (
      fixture.nativeElement as HTMLElement
    ).querySelectorAll('tbody tr');

    expect(rows.length).toBe(1);
    expect(rows[0].textContent).toContain(shipment.trackingNumber);
  });

  it('does not duplicate existing tracked shipments', () => {
    render();

    changeInput(
      'input[formControlName="value"]',
      shipment.trackingNumber
    );

    clickButton('Track shipment');

    const rows = (
      fixture.nativeElement as HTMLElement
    ).querySelectorAll('tbody tr');

    expect(rows.length).toBe(1);
  });

  it('filters shipments by tracking number', () => {
    render();

    changeInput('input[type="search"]', 'unknown');

    expect(text()).toContain('No matching shipments found');

    changeInput('input[type="search"]', 'ef-test');

    expect(text()).toContain(shipment.trackingNumber);
  });

  it('filters shipments by lifecycle status', () => {
    render();

    changeInput('select:not([formControlName])', 'DELIVERED');

    expect(text()).toContain('No matching shipments found');

    changeInput('select:not([formControlName])', 'CREATED');

    expect(text()).toContain(shipment.trackingNumber);
  });

  it('does not cancel when confirmation is declined', () => {
    const confirmation = vi.spyOn(window, 'confirm')
      .mockReturnValue(false);

    try {
      render();
      clickButton('View details');
      clickButton('Cancel shipment');

      expect(confirmation).toHaveBeenCalledOnce();
      expect(api.executeAction).not.toHaveBeenCalled();
    } finally {
      confirmation.mockRestore();
    }
  });

  it('cancels when confirmation is accepted', () => {
    const confirmation = vi.spyOn(window, 'confirm')
      .mockReturnValue(true);

    api.executeAction.mockReturnValue(of({
      ...shipment,
      status: 'CANCELLED',
      version: 1
    }));

    try {
      render();
      clickButton('View details');
      clickButton('Cancel shipment');

      expect(api.executeAction)
        .toHaveBeenCalledWith(shipment.id, 'CANCEL');

      expect(text()).toContain('Shipment cancelled');
    } finally {
      confirmation.mockRestore();
    }
  });

  it('renews shipment read permission after unauthorized access', async () => {
    api.getShipments.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    render();
    clickButton('Renew access');

    await fixture.whenStable();

    expect(auth.requestPermission)
      .toHaveBeenCalledWith(Permissions.ShipmentsRead);
  });

  it('renews shipment write permission after unauthorized mutation', async () => {
    api.executeAction.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    render();
    clickButton('View details');
    clickButton('Prepare for dispatch');
    clickButton('Renew access');

    await fixture.whenStable();

    expect(auth.requestPermission)
      .toHaveBeenCalledWith(Permissions.ShipmentsWrite);

    expect(api.executeAction).toHaveBeenCalledOnce();
  });

  it('requests login when no authenticated session exists', async () => {
    auth.isAuthenticated.mockReturnValue(false);

    api.getShipments.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    render();
    clickButton('Renew access');

    await fixture.whenStable();

    expect(auth.login).toHaveBeenCalledOnce();
    expect(auth.requestPermission).not.toHaveBeenCalled();
  });

  it('does not offer authentication renewal for forbidden requests', () => {
    api.getShipments.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 403 }))
    );

    render();

    expect(text()).not.toContain('Renew access');
  });

  it('offers authentication recovery for token initialization errors', () => {
    api.getShipments.mockReturnValue(
      throwError(() => new Error('Token acquisition failed'))
    );

    render();

    expect(text()).toContain('Renew access');
  });

  it('handles authentication recovery failure', async () => {
    auth.requestPermission.mockRejectedValue(
      new Error('Authentication failed')
    );

    api.getShipments.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    render();
    clickButton('Renew access');

    await fixture.whenStable();
    fixture.detectChanges();

    expect(text()).toContain('Authentication recovery failed');
  });
});
