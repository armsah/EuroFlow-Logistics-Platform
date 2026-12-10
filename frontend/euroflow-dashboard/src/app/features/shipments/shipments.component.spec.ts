import { TestBed } from '@angular/core/testing';

import { ShipmentsComponent } from './shipments.component';

describe('ShipmentsComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ShipmentsComponent],
    }).compileComponents();
  });

  it('should create the component', () => {
    const fixture =
      TestBed.createComponent(ShipmentsComponent);

    expect(fixture.componentInstance).toBeTruthy();
  });

  it('should render the module heading', () => {
    const fixture =
      TestBed.createComponent(ShipmentsComponent);

    fixture.detectChanges();

    const element: HTMLElement = fixture.nativeElement;

    expect(
      element.querySelector('h1')?.textContent,
    ).toContain('Shipment Management');
  });

  it('should display the integration pending state', () => {
    const fixture =
      TestBed.createComponent(ShipmentsComponent);

    fixture.detectChanges();

    const element: HTMLElement = fixture.nativeElement;

    expect(element.textContent).toContain(
      'API integration pending',
    );
  });
});
