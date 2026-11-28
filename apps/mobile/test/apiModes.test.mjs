import assert from 'node:assert/strict';
import test from 'node:test';

import { resolveDevelopmentMockPayments } from '../src/services/apiModes.ts';

test('mock payments stay disabled unless explicitly enabled in a development build', () => {
  assert.equal(resolveDevelopmentMockPayments(true, 'true'), true);
  assert.equal(resolveDevelopmentMockPayments(true, 'false'), false);
  assert.equal(resolveDevelopmentMockPayments(true, undefined), false);
  assert.equal(resolveDevelopmentMockPayments(false, 'true'), false);
});
