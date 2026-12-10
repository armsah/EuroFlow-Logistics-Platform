import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { provideRouter } from '@angular/router';

import {
  beforeEach,
  describe,
  expect,
  it,
  vi
} from 'vitest';

import { App } from './app';
import { AuthService } from './core/auth/auth.service';

describe('App', () => {
  const auth = {
    isAuthenticated: signal(false),
    displayName: signal('EuroFlow User'),
    logout: vi.fn().mockResolvedValue(undefined)
  };

  beforeEach(async () => {
    auth.isAuthenticated.set(false);
    vi.clearAllMocks();

    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: auth
        }
      ]
    }).compileComponents();
  });

  it('creates the application', () => {
    const fixture = TestBed.createComponent(App);

    expect(fixture.componentInstance).toBeTruthy();
  });

  it('renders the authenticated EuroFlow brand', () => {
    auth.isAuthenticated.set(true);

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .toContain('EuroFlow');
  });

  it('renders four authenticated navigation links', () => {
    auth.isAuthenticated.set(true);

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelectorAll(
        '.navigation-link'
      ).length
    ).toBe(4);
  });

  it('provides accessible navigation', () => {
    auth.isAuthenticated.set(true);

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelector('nav[aria-label]')
    ).toBeTruthy();
  });

  it('provides a skip link', () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelector(
        'a[href="#main-content"]'
      )
    ).toBeTruthy();
  });

  it('hides navigation when unauthenticated', () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelectorAll(
        '.navigation-link'
      ).length
    ).toBe(0);
  });

  it('hides sign-out controls when unauthenticated', () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelector('.auth-controls')
    ).toBeNull();
  });

  it('displays the authenticated user', () => {
    auth.isAuthenticated.set(true);

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent)
      .toContain('EuroFlow User');
  });

  it('initiates sign-out', async () => {
    auth.isAuthenticated.set(true);

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    const button: HTMLButtonElement =
      fixture.nativeElement.querySelector(
        '.auth-controls button'
      );

    button.click();

    await fixture.whenStable();

    expect(auth.logout).toHaveBeenCalledOnce();
  });
});
