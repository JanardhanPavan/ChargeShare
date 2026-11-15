import assert from 'node:assert/strict';
import test from 'node:test';

import { formatLocalDateTime, parseLocalDateTime } from '../src/discovery/localDateTime.ts';

test('round-trips local minute precision without converting to UTC', () => {
  const date = new Date(2026, 10, 9, 19, 45);
  const value = formatLocalDateTime(date);

  assert.equal(value, '2026-11-09T19:45');
  assert.equal(parseLocalDateTime(value)?.getTime(), date.getTime());
});

test('rejects malformed and impossible local date-times', () => {
  assert.equal(parseLocalDateTime(''), null);
  assert.equal(parseLocalDateTime('2026-02-30T09:00'), null);
  assert.equal(parseLocalDateTime('2026-11-09 09:00'), null);
});
