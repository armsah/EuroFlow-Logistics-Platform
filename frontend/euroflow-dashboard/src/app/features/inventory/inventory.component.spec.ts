import { TestBed } from '@angular/core/testing';

import { InventoryComponent } from './inventory.component';

describe('InventoryComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [InventoryComponent],
    }).compileComponents();
  });

  it('should create the component', () => {
    const fixture =
      TestBed.createComponent(InventoryComponent);

    expect(fixture.componentInstance).toBeTruthy();
  });

  it('should render the module heading', () => {
    const fixture =
      TestBed.createComponent(InventoryComponent);

    fixture.detectChanges();

    const element: HTMLElement = fixture.nativeElement;

    expect(
      element.querySelector('h1')?.textContent,
    ).toContain('Inventory Management');
  });

  it('should display the integration pending state', () => {
    const fixture =
      TestBed.createComponent(InventoryComponent);

    fixture.detectChanges();

    const element: HTMLElement = fixture.nativeElement;

    expect(element.textContent).toContain(
      'API integration pending',
    );
  });
});
