import { expect, it } from 'vitest';
import { isGatewayApi } from './bearer.interceptor';

it('only permits bearer headers on same-origin Gateway business paths', () => {
  const origin = 'http://localhost:4200';
  expect(isGatewayApi('/api/preferences/me', origin)).toBe(true);
  expect(isGatewayApi(`${origin}/api/cities`, origin)).toBe(true);
  expect(isGatewayApi('/health/gateway', origin)).toBe(false);
  expect(isGatewayApi('/api-proxy', origin)).toBe(false);
  expect(isGatewayApi('//outside.invalid/api/cities', origin)).toBe(false);
  expect(isGatewayApi('http://localhost:8089/api/cities', origin)).toBe(false);
});
