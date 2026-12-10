import { HttpErrorResponse } from '@angular/common/http';
import { describe, expect, it } from 'vitest';

import { resolveApiError } from './api-error';

describe('API error handling', () => {
  it.each([
    [0, false, true],
    [400, false, false],
    [401, true, false],
    [403, false, false],
    [404, false, false],
    [409, false, false],
    [429, false, true],
    [500, false, true],
    [502, false, true],
    [503, false, true]
  ])(
    'classifies HTTP status %s',
    (status, authenticationRequired, retryable) => {
      const result = resolveApiError(
        new HttpErrorResponse({ status })
      );

      expect(result.authenticationRequired)
        .toBe(authenticationRequired);

      expect(result.retryable).toBe(retryable);
      expect(result.message.length).toBeGreaterThan(0);
    }
  );

  it('handles authentication initialization errors', () => {
    expect(
      resolveApiError(new Error('Authentication failed'))
        .authenticationRequired
    ).toBe(true);
  });

  it('does not expose sensitive backend error details', () => {
    const result = resolveApiError(
      new HttpErrorResponse({
        status: 500,
        error: {
          detail: 'Sensitive database connection details'
        }
      })
    );

    expect(result.message).not.toContain('database');
  });
});
