import { describe, expect, it } from 'vitest';

import {
  isValidAuthConfiguration
} from './auth.config';

describe('Authentication configuration', () => {
  const valid = {
    tenantId: '11111111-1111-1111-1111-111111111111',
    clientId: '22222222-2222-2222-2222-222222222222',
    apiClientId: '33333333-3333-3333-3333-333333333333'
  };

  it('accepts valid configuration', () => {
    expect(isValidAuthConfiguration(valid)).toBe(true);
  });

  it.each([
    null,
    undefined,
    '',
    123,
    {},
    { ...valid, tenantId: undefined },
    { ...valid, clientId: 'invalid' },
    { ...valid, apiClientId: 'replace_me' }
  ])('rejects invalid configuration %#', value => {
    expect(isValidAuthConfiguration(value)).toBe(false);
  });
});
