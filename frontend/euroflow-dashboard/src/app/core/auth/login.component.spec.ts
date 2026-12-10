import { TestBed } from '@angular/core/testing';

import {
  beforeEach,
  describe,
  expect,
  it,
  vi
} from 'vitest';

import { LoginComponent } from './login.component';
import { AuthService } from './auth.service';

describe('Login component', () => {
  const auth = {
    login: vi.fn()
  };

  beforeEach(async () => {
    vi.resetAllMocks();
    auth.login.mockResolvedValue(undefined);

    await TestBed.configureTestingModule({
      imports: [LoginComponent],
      providers: [
        {
          provide: AuthService,
          useValue: auth
        }
      ]
    }).compileComponents();
  });

  it('creates the login component', () => {
    const fixture = TestBed.createComponent(LoginComponent);

    expect(fixture.componentInstance).toBeTruthy();
  });

  it('renders the Microsoft sign-in button', () => {
    const fixture = TestBed.createComponent(LoginComponent);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelector('button').textContent
    ).toContain('Sign in with Microsoft');
  });

  it('initiates authentication', async () => {
    const fixture = TestBed.createComponent(LoginComponent);
    fixture.detectChanges();

    fixture.nativeElement.querySelector('button').click();

    await fixture.whenStable();

    expect(auth.login).toHaveBeenCalledOnce();
  });

  it('displays authentication failures', async () => {
    auth.login.mockRejectedValue(new Error('Login failed'));

    const fixture = TestBed.createComponent(LoginComponent);
    fixture.detectChanges();

    fixture.nativeElement.querySelector('button').click();

    await fixture.whenStable();
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelector('[role="alert"]')
        .textContent
    ).toContain('Sign-in failed');
  });
});
