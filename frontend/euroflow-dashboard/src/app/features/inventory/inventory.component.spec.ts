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

import { InventoryComponent } from './inventory.component';

import {
  InventoryApiService
} from '../../core/services/inventory-api.service';

import {
  InventoryItem
} from '../../core/models/inventory.model';

import { AuthService } from '../../core/auth/auth.service';
import { Permissions } from '../../core/auth/auth.permissions';

describe('InventoryComponent', () => {
  const item: InventoryItem = {
    id: 'inventory-001',
    sku: 'SKU-001',
    totalQuantity: 100,
    reservedQuantity: 25,
    availableQuantity: 75,
    createdAt: '2026-01-01T10:00:00Z',
    version: 0
  };

  const lowStockItem: InventoryItem = {
    ...item,
    id: 'inventory-002',
    sku: 'SKU-002',
    totalQuantity: 10,
    reservedQuantity: 5,
    availableQuantity: 5
  };

  const emptyItem: InventoryItem = {
    ...item,
    id: 'inventory-003',
    sku: 'SKU-003',
    totalQuantity: 0,
    reservedQuantity: 0,
    availableQuantity: 0
  };

  const api = {
    getItems: vi.fn(),
    createItem: vi.fn(),
    replenish: vi.fn()
  };

  const auth = {
    isAuthenticated: vi.fn(),
    requestPermission: vi.fn(),
    login: vi.fn()
  };

  beforeEach(async () => {
    vi.resetAllMocks();

    api.getItems.mockReturnValue(of([]));
    api.createItem.mockReturnValue(of(item));

    api.replenish.mockReturnValue(of({
      ...item,
      totalQuantity: 150,
      availableQuantity: 125,
      version: 1
    }));

    auth.isAuthenticated.mockReturnValue(true);
    auth.requestPermission.mockResolvedValue(undefined);
    auth.login.mockResolvedValue(undefined);

    await TestBed.configureTestingModule({
      imports: [InventoryComponent],
      providers: [
        {
          provide: InventoryApiService,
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
    const fixture = TestBed.createComponent(
      InventoryComponent
    );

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

  function submit(
    root: HTMLElement,
    index: number
  ): void {
    root.querySelectorAll('form')[index].dispatchEvent(
      new Event('submit', {
        bubbles: true,
        cancelable: true
      })
    );
  }

  function populateCreateForm(root: HTMLElement): void {
    enterValue(root, '#create-sku', 'SKU-001');
    enterValue(root, '#initial-quantity', '100');
  }

  function populateReplenishForm(root: HTMLElement): void {
    enterValue(root, '#replenish-sku', 'SKU-001');
    enterValue(root, '#replenish-quantity', '50');
  }

  it('creates the inventory component', () => {
    expect(createFixture().componentInstance).toBeTruthy();
  });

  it('renders the inventory management heading', () => {
    expect(createFixture().nativeElement.textContent)
      .toContain('Inventory Management');
  });

  it('loads inventory on initialization', () => {
    createFixture();

    expect(api.getItems).toHaveBeenCalledOnce();
  });

  it('renders the empty state', () => {
    expect(createFixture().nativeElement.textContent)
      .toContain('No matching inventory items found');
  });

  it('renders inventory records', () => {
    api.getItems.mockReturnValue(of([item]));

    const fixture = createFixture();

    expect(fixture.nativeElement.textContent)
      .toContain('SKU-001');

    expect(
      fixture.nativeElement.querySelectorAll('tbody tr').length
    ).toBe(1);
  });

  it('renders stock metrics', () => {
    api.getItems.mockReturnValue(of([item, lowStockItem]));

    const fixture = createFixture();

    const values = Array.from(
      fixture.nativeElement.querySelectorAll('.metric strong')
    ).map(element => (element as HTMLElement).textContent);

    expect(values).toEqual([
      '2',
      '110',
      '30',
      '80',
      '1'
    ]);
  });

  it('renders reservation utilization', () => {
    api.getItems.mockReturnValue(of([item]));

    const fixture = createFixture();

    const progress = fixture.nativeElement.querySelector(
      'progress'
    ) as HTMLProgressElement;

    expect(progress.value).toBe(25);
  });

  it('renders loading state', () => {
    const response = new Subject<readonly InventoryItem[]>();

    api.getItems.mockReturnValue(response);

    const fixture = createFixture();

    expect(fixture.nativeElement.textContent)
      .toContain('Loading inventory');

    response.next([]);
    response.complete();

    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .not.toContain('Loading inventory');
  });

  it('rejects empty SKU creation', () => {
    const fixture = createFixture();

    submit(fixture.nativeElement, 0);
    fixture.detectChanges();

    expect(api.createItem).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent)
      .toContain('Enter a non-blank SKU');
  });

  it('rejects whitespace-only SKU creation', () => {
    const fixture = createFixture();

    enterValue(fixture.nativeElement, '#create-sku', '   ');

    submit(fixture.nativeElement, 0);

    expect(api.createItem).not.toHaveBeenCalled();
  });

  it.each(['-1', '1.5', '2147483648', ''])(
    'rejects invalid initial quantity %s',
    quantity => {
      const fixture = createFixture();

      populateCreateForm(fixture.nativeElement);

      enterValue(
        fixture.nativeElement,
        '#initial-quantity',
        quantity
      );

      submit(fixture.nativeElement, 0);

      expect(api.createItem).not.toHaveBeenCalled();
    }
  );

  it('accepts zero initial quantity', () => {
    const fixture = createFixture();

    enterValue(fixture.nativeElement, '#create-sku', 'SKU-003');

    submit(fixture.nativeElement, 0);

    expect(api.createItem).toHaveBeenCalledWith({
      sku: 'SKU-003',
      initialQuantity: 0
    });
  });

  it('creates inventory using validated data', () => {
    const fixture = createFixture();

    populateCreateForm(fixture.nativeElement);
    submit(fixture.nativeElement, 0);

    expect(api.createItem).toHaveBeenCalledWith({
      sku: 'SKU-001',
      initialQuantity: 100
    });
  });

  it('trims SKU values', () => {
    const fixture = createFixture();

    enterValue(
      fixture.nativeElement,
      '#create-sku',
      ' SKU-001 '
    );

    submit(fixture.nativeElement, 0);

    expect(api.createItem).toHaveBeenCalledWith({
      sku: 'SKU-001',
      initialQuantity: 0
    });
  });

  it('displays successful inventory creation', () => {
    const fixture = createFixture();

    populateCreateForm(fixture.nativeElement);
    submit(fixture.nativeElement, 0);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .toContain('created successfully');
  });

  it('adds newly created inventory to the table', () => {
    const fixture = createFixture();

    populateCreateForm(fixture.nativeElement);
    submit(fixture.nativeElement, 0);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelectorAll('tbody tr').length
    ).toBe(1);
  });

  it('resets the creation form', () => {
    const fixture = createFixture();

    populateCreateForm(fixture.nativeElement);
    submit(fixture.nativeElement, 0);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelector('#create-sku').value
    ).toBe('');
  });

  it('prevents duplicate pending creation requests', () => {
    const response = new Subject<InventoryItem>();

    api.createItem.mockReturnValue(response);

    const fixture = createFixture();

    populateCreateForm(fixture.nativeElement);

    submit(fixture.nativeElement, 0);
    submit(fixture.nativeElement, 0);

    expect(api.createItem).toHaveBeenCalledOnce();

    response.next(item);
    response.complete();
  });

  it('rejects empty replenishment SKU', () => {
    const fixture = createFixture();

    submit(fixture.nativeElement, 1);

    expect(api.replenish).not.toHaveBeenCalled();
  });

  it.each(['0', '-1', '1.5', '2147483648', ''])(
    'rejects invalid replenishment quantity %s',
    quantity => {
      const fixture = createFixture();

      populateReplenishForm(fixture.nativeElement);

      enterValue(
        fixture.nativeElement,
        '#replenish-quantity',
        quantity
      );

      submit(fixture.nativeElement, 1);

      expect(api.replenish).not.toHaveBeenCalled();
    }
  );

  it('replenishes stock using validated data', () => {
    const fixture = createFixture();

    populateReplenishForm(fixture.nativeElement);
    submit(fixture.nativeElement, 1);

    expect(api.replenish).toHaveBeenCalledWith({
      sku: 'SKU-001',
      quantity: 50
    });
  });

  it('updates existing inventory without duplicate rows', () => {
    api.getItems.mockReturnValue(of([item]));

    const fixture = createFixture();

    populateReplenishForm(fixture.nativeElement);
    submit(fixture.nativeElement, 1);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelectorAll('tbody tr').length
    ).toBe(1);

    expect(
      fixture.nativeElement.querySelector('tbody').textContent
    ).toContain('150');
  });

  it('displays successful replenishment', () => {
    const fixture = createFixture();

    populateReplenishForm(fixture.nativeElement);
    submit(fixture.nativeElement, 1);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .toContain('Stock replenished successfully');
  });

  it('prevents duplicate pending replenishment requests', () => {
    const response = new Subject<InventoryItem>();

    api.replenish.mockReturnValue(response);

    const fixture = createFixture();

    populateReplenishForm(fixture.nativeElement);

    submit(fixture.nativeElement, 1);
    submit(fixture.nativeElement, 1);

    expect(api.replenish).toHaveBeenCalledOnce();

    response.next(item);
    response.complete();
  });

  it('prevents concurrent inventory mutations', () => {
    const response = new Subject<InventoryItem>();

    api.createItem.mockReturnValue(response);

    const fixture = createFixture();

    populateCreateForm(fixture.nativeElement);
    populateReplenishForm(fixture.nativeElement);

    submit(fixture.nativeElement, 0);
    submit(fixture.nativeElement, 1);

    expect(api.replenish).not.toHaveBeenCalled();

    response.next(item);
    response.complete();
  });

  it('selects an existing SKU for replenishment', () => {
    api.getItems.mockReturnValue(of([item]));

    const fixture = createFixture();

    fixture.nativeElement.querySelector(
      'button[aria-label="Replenish SKU-001"]'
    ).click();

    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelector(
        '#replenish-sku'
      ).value
    ).toBe('SKU-001');
  });

  it('filters inventory by SKU', () => {
    api.getItems.mockReturnValue(
      of([item, lowStockItem, emptyItem])
    );

    const fixture = createFixture();

    enterValue(
      fixture.nativeElement,
      '#inventory-search',
      'SKU-002'
    );

    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelectorAll('tbody tr').length
    ).toBe(1);

    expect(
      fixture.nativeElement.querySelector('tbody').textContent
    ).toContain('SKU-002');
  });

  it.each([
    ['AVAILABLE', 'SKU-001'],
    ['LOW_STOCK', 'SKU-002'],
    ['OUT_OF_STOCK', 'SKU-003']
  ])('filters stock status %s', (status, sku) => {
    api.getItems.mockReturnValue(
      of([item, lowStockItem, emptyItem])
    );

    const fixture = createFixture();

    const select = fixture.nativeElement.querySelector(
      '#stock-filter'
    ) as HTMLSelectElement;

    select.value = status;
    select.dispatchEvent(new Event('change'));

    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelectorAll('tbody tr').length
    ).toBe(1);

    expect(
      fixture.nativeElement.querySelector('tbody').textContent
    ).toContain(sku);
  });

  it('refreshes operational inventory', () => {
    const fixture = createFixture();

    const buttons = Array.from(
      fixture.nativeElement.querySelectorAll('button')
    ) as HTMLButtonElement[];

    buttons.find(
      button => button.textContent?.includes('Refresh inventory')
    )!.click();

    expect(api.getItems).toHaveBeenCalledTimes(2);
  });

  it('displays inventory retrieval failures', () => {
    api.getItems.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 503 }))
    );

    expect(createFixture().nativeElement.textContent)
      .toContain('could not complete the request');
  });

  it('displays authorization failures', () => {
    api.getItems.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 403 }))
    );

    expect(createFixture().nativeElement.textContent)
      .toContain('do not have permission');
  });

  it('displays duplicate SKU conflicts', () => {
    api.createItem.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 409 }))
    );

    const fixture = createFixture();

    populateCreateForm(fixture.nativeElement);
    submit(fixture.nativeElement, 0);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .toContain('conflicts with the current resource state');
  });

  it('displays missing SKU errors', () => {
    api.replenish.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 404 }))
    );

    const fixture = createFixture();

    populateReplenishForm(fixture.nativeElement);
    submit(fixture.nativeElement, 1);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .toContain('requested resource was not found');
  });

  it('recovers authentication using inventory read permission', async () => {
    api.getItems.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    const fixture = createFixture();

    fixture.nativeElement.querySelector(
      '.error-banner button'
    ).click();

    await fixture.whenStable();

    expect(auth.requestPermission).toHaveBeenCalledWith(
      Permissions.InventoryRead
    );
  });

  it('recovers authentication using inventory write permission', async () => {
    api.replenish.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    const fixture = createFixture();

    populateReplenishForm(fixture.nativeElement);
    submit(fixture.nativeElement, 1);
    fixture.detectChanges();

    fixture.nativeElement.querySelector(
      '.error-banner button'
    ).click();

    await fixture.whenStable();

    expect(auth.requestPermission).toHaveBeenCalledWith(
      Permissions.InventoryWrite
    );
  });

  it('initiates login when the account is unavailable', async () => {
    auth.isAuthenticated.mockReturnValue(false);

    api.getItems.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    const fixture = createFixture();

    fixture.nativeElement.querySelector(
      '.error-banner button'
    ).click();

    await fixture.whenStable();

    expect(auth.login).toHaveBeenCalledOnce();
  });

  it('handles authentication recovery failure', async () => {
    auth.requestPermission.mockRejectedValue(
      new Error('Authentication failed')
    );

    api.getItems.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 }))
    );

    const fixture = createFixture();

    fixture.nativeElement.querySelector(
      '.error-banner button'
    ).click();

    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .toContain('Authentication recovery failed');
  });
});
