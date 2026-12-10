import { TestBed } from '@angular/core/testing';

import { OrdersComponent } from './orders.component';

describe('OrdersComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [OrdersComponent],
    }).compileComponents();
  });

  it('should create the component', () => {
    const fixture =
      TestBed.createComponent(OrdersComponent);

    expect(fixture.componentInstance).toBeTruthy();
  });

  it('should render the module heading', () => {
    const fixture =
      TestBed.createComponent(OrdersComponent);

    fixture.detectChanges();

    const element: HTMLElement = fixture.nativeElement;

    expect(
      element.querySelector('h1')?.textContent,
    ).toContain('Order Management');
  });

  it('should display the integration pending state', () => {
    const fixture =
      TestBed.createComponent(OrdersComponent);

    fixture.detectChanges();

    const element: HTMLElement = fixture.nativeElement;

    expect(element.textContent).toContain(
      'API integration pending',
    );
  });
});
