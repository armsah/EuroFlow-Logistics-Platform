import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { DashboardComponent } from './dashboard.component';

describe('DashboardComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [provideRouter([])],
    }).compileComponents();
  });

  it('should create the dashboard', () => {
    const fixture =
      TestBed.createComponent(DashboardComponent);

    expect(fixture.componentInstance).toBeTruthy();
  });

  it('should render the dashboard heading', () => {
    const fixture =
      TestBed.createComponent(DashboardComponent);

    fixture.detectChanges();

    const element: HTMLElement = fixture.nativeElement;

    expect(
      element.querySelector('h1')?.textContent,
    ).toContain('Operations Dashboard');
  });

  it('should display three logistics modules', () => {
    const fixture =
      TestBed.createComponent(DashboardComponent);

    fixture.detectChanges();

    const element: HTMLElement = fixture.nativeElement;

    expect(
      element.querySelectorAll('.module-card').length,
    ).toBe(3);
  });

  it('should display four workflow stages', () => {
    const fixture =
      TestBed.createComponent(DashboardComponent);

    fixture.detectChanges();

    const element: HTMLElement = fixture.nativeElement;

    expect(
      element.querySelectorAll('.workflow-step').length,
    ).toBe(4);
  });

  it('should not claim that backend integration is active', () => {
    const fixture =
      TestBed.createComponent(DashboardComponent);

    fixture.detectChanges();

    const element: HTMLElement = fixture.nativeElement;

    expect(element.textContent).toContain(
      'Foundation configured',
    );
  });
});
