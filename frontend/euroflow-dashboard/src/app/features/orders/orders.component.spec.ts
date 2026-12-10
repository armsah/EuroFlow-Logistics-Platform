import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';

import {
  beforeEach,
  describe,
  expect,
  it,
  vi
} from 'vitest';

import {
  of,
  Subject,
  throwError
} from 'rxjs';

import { OrdersComponent } from './orders.component';

import {
  OrderApiService
} from '../../core/services/order-api.service';

import { AuthService } from '../../core/auth/auth.service';
import { Permissions } from '../../core/auth/auth.permissions';
import { Order } from '../../core/models/order.model';

describe('OrdersComponent', () => {
  const order: Order = {
    id: 'order-001',
    customerReference: 'CUSTOMER-001',
    sku: 'SKU-001',
    quantity: 5,
    status: 'CREATED',
    createdAt: '2026-01-01T10:00:00Z'
  };

  const deliveredOrder: Order = {
    ...order,
    id: 'order-002',
    customerReference: 'CUSTOMER-002',
    status: 'DELIVERED'
  };

  const api = {
    getOrders: vi.fn(),
    createOrder: vi.fn()
  };

  const auth = {
    isAuthenticated: vi.fn(),
    requestPermission: vi.fn(),
    login: vi.fn()
  };

  beforeEach(async () => {
    vi.resetAllMocks();

    api.getOrders.mockReturnValue(of([]));
    api.createOrder.mockReturnValue(of(order));

    auth.isAuthenticated.mockReturnValue(true);
    auth.requestPermission.mockResolvedValue(undefined);
    auth.login.mockResolvedValue(undefined);

    await TestBed.configureTestingModule({
      imports: [OrdersComponent],
      providers: [
        {
          provide: OrderApiService,
          useValue: api
        },
        {
          provide: AuthService,
          useValue: auth
        }
      ]
    }).compileComponents();
  });

  function createFixture() {
    const fixture = TestBed.createComponent(OrdersComponent);
    fixture.detectChanges();
    return fixture;
  }

  function enterValue(
    root: HTMLElement,
    selector: string,
    value: string
  ): void {
    const input = root.querySelector<HTMLInputElement>(
      selector
    )!;

    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  function populateForm(root: HTMLElement): void {
    enterValue(root, '#customer-reference', 'CUSTOMER-001');
    enterValue(root, '#sku', 'SKU-001');
    enterValue(root, '#quantity', '5');
  }

  function submit(root: HTMLElement): void {
    root.querySelector('form')!.dispatchEvent(
      new Event('submit', {
        bubbles: true,
        cancelable: true
      })
    );
  }

  it('creates the order management component', () => {
    expect(createFixture().componentInstance).toBeTruthy();
  });

  it('renders the order management heading', () => {
    expect(createFixture().nativeElement.textContent)
      .toContain('Order Management');
  });

  it('loads orders on initialization', () => {
    createFixture();

    expect(api.getOrders).toHaveBeenCalledOnce();
  });

  it('renders an empty state', () => {
    expect(createFixture().nativeElement.textContent)
      .toContain('No matching orders found');
  });

  it('renders existing orders', () => {
    api.getOrders.mockReturnValue(of([order]));

    const fixture = createFixture();

    expect(fixture.nativeElement.textContent)
      .toContain('CUSTOMER-001');

    expect(fixture.nativeElement.textContent)
      .toContain('SKU-001');
  });

  it('renders a loading state', () => {
    const response = new Subject<readonly Order[]>();

    api.getOrders.mockReturnValue(response);

    const fixture = createFixture();

    expect(fixture.nativeElement.textContent)
      .toContain('Loading orders');

    response.next([]);
    response.complete();

    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .not.toContain('Loading orders');
  });

  it('rejects empty form submissions', () => {
    const fixture = createFixture();

    submit(fixture.nativeElement);
    fixture.detectChanges();

    expect(api.createOrder).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent)
      .toContain('Enter a non-blank reference');
  });

  it.each(['0', '-1', '1.5', '2147483648'])(
    'rejects invalid quantity %s',
    quantity => {
      const fixture = createFixture();

      populateForm(fixture.nativeElement);

      enterValue(
        fixture.nativeElement,
        '#quantity',
        quantity
      );

      submit(fixture.nativeElement);

      expect(api.createOrder).not.toHaveBeenCalled();
    }
  );

  it('rejects whitespace-only customer references', () => {
    const fixture = createFixture();

    populateForm(fixture.nativeElement);

    enterValue(
      fixture.nativeElement,
      '#customer-reference',
      '   '
    );

    submit(fixture.nativeElement);

    expect(api.createOrder).not.toHaveBeenCalled();
  });

  it('rejects whitespace-only product SKUs', () => {
    const fixture = createFixture();

    populateForm(fixture.nativeElement);

    enterValue(fixture.nativeElement, '#sku', '   ');

    submit(fixture.nativeElement);

    expect(api.createOrder).not.toHaveBeenCalled();
  });

  it('creates a valid order', () => {
    const fixture = createFixture();

    populateForm(fixture.nativeElement);
    submit(fixture.nativeElement);

    expect(api.createOrder).toHaveBeenCalledWith({
      customerReference: 'CUSTOMER-001',
      sku: 'SKU-001',
      quantity: 5
    });
  });

  it('displays successful order creation', () => {
    const fixture = createFixture();

    populateForm(fixture.nativeElement);
    submit(fixture.nativeElement);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .toContain('created successfully');
  });

  it('adds newly created orders to the table', () => {
    const fixture = createFixture();

    populateForm(fixture.nativeElement);
    submit(fixture.nativeElement);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelectorAll('tbody tr').length
    ).toBe(1);
  });

  it('resets the form after successful creation', () => {
    const fixture = createFixture();

    populateForm(fixture.nativeElement);
    submit(fixture.nativeElement);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelector(
        '#customer-reference'
      ).value
    ).toBe('');
  });

  it('prevents duplicate submissions while pending', () => {
    const response = new Subject<Order>();

    api.createOrder.mockReturnValue(response);

    const fixture = createFixture();

    populateForm(fixture.nativeElement);

    submit(fixture.nativeElement);
    submit(fixture.nativeElement);

    expect(api.createOrder).toHaveBeenCalledOnce();

    response.next(order);
    response.complete();
  });

  it('displays order retrieval failures', () => {
    api.getOrders.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 503 }))
    );

    const fixture = createFixture();

    expect(fixture.nativeElement.textContent)
      .toContain('could not complete the request');
  });

  it('displays authorization failures', () => {
    api.getOrders.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 403 }))
    );

    expect(createFixture().nativeElement.textContent)
      .toContain('do not have permission');
  });

  it('displays order creation conflicts', () => {
    api.createOrder.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 409 }))
    );

    const fixture = createFixture();

    populateForm(fixture.nativeElement);
    submit(fixture.nativeElement);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .toContain('conflicts with the current resource state');
  });

  it('filters orders by customer reference', () => {
    api.getOrders.mockReturnValue(
      of([order, deliveredOrder])
    );

    const fixture = createFixture();

    enterValue(
      fixture.nativeElement,
      '#order-search',
      'CUSTOMER-002'
    );

    fixture.detectChanges();

    const rows = fixture.nativeElement.querySelectorAll(
      'tbody tr'
    );

    expect(rows.length).toBe(1);
    expect(rows[0].textContent).toContain('CUSTOMER-002');
  });

  it('filters orders by status', () => {
    api.getOrders.mockReturnValue(
      of([order, deliveredOrder])
    );

    const fixture = createFixture();

    const select = fixture.nativeElement.querySelector(
      '#status-filter'
    ) as HTMLSelectElement;

    select.value = 'DELIVERED';
    select.dispatchEvent(new Event('change'));

    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelectorAll('tbody tr').length
    ).toBe(1);

    expect(
      fixture.nativeElement.querySelector('tbody').textContent
    ).toContain('CUSTOMER-002');
  });

  it('refreshes operational orders', () => {
    const fixture = createFixture();

    const buttons = Array.from(
      fixture.nativeElement.querySelectorAll('button')
    ) as HTMLButtonElement[];

    buttons.find(
      button => button.textContent?.includes('Refresh orders')
    )!.click();

    expect(api.getOrders).toHaveBeenCalledTimes(2);
  });

  it('recovers authentication using the read permission', async () => {
    api.getOrders.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    const fixture = createFixture();

    fixture.nativeElement.querySelector(
      '.error-banner button'
    ).click();

    await fixture.whenStable();

    expect(auth.requestPermission).toHaveBeenCalledWith(
      Permissions.OrdersRead
    );
  });

  it('recovers authentication using the write permission', async () => {
    api.createOrder.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    const fixture = createFixture();

    populateForm(fixture.nativeElement);
    submit(fixture.nativeElement);
    fixture.detectChanges();

    fixture.nativeElement.querySelector(
      '.error-banner button'
    ).click();

    await fixture.whenStable();

    expect(auth.requestPermission).toHaveBeenCalledWith(
      Permissions.OrdersWrite
    );
  });
});
