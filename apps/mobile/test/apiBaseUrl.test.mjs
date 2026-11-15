import assert from 'node:assert/strict';
import test from 'node:test';

import { resolveApiBaseUrl } from '../src/services/apiBaseUrl.ts';

test('uses an explicit API URL for preview and production builds', () => {
  assert.equal(resolveApiBaseUrl({
    configuredUrl: 'https://api.example.test/api/v1/',
    platform: 'native',
    development: false,
  }), 'https://api.example.test/api/v1');
});

test('uses localhost and the configured port for Web development', () => {
  assert.equal(resolveApiBaseUrl({
    configuredPort: '8180',
    platform: 'web',
    development: true,
  }), 'http://localhost:8180/api/v1');
});

test('uses the Expo host address with the API port for native development', () => {
  assert.equal(resolveApiBaseUrl({
    configuredPort: '8180',
    hostUri: '192.168.1.42:8081',
    platform: 'native',
    development: true,
  }), 'http://192.168.1.42:8180/api/v1');
});

test('requires an explicit URL for release builds and native development without a host', () => {
  assert.equal(resolveApiBaseUrl({ platform: 'web', development: false }), null);
  assert.equal(resolveApiBaseUrl({ platform: 'native', development: true }), null);
});

test('falls back to the development API port if the configured port is invalid', () => {
  assert.equal(resolveApiBaseUrl({
    configuredPort: '70000',
    platform: 'web',
    development: true,
  }), 'http://localhost:8080/api/v1');
});
