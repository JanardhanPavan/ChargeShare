import assert from 'node:assert/strict';
import test from 'node:test';

import { mapMarkerPosition } from '../src/discovery/mapProjection.ts';

test('places the search center near the middle of the schematic map', () => {
  assert.deepEqual(mapMarkerPosition(17.385, 78.487, 17.385, 78.487, 5), {
    left: '50%',
    top: '48%',
  });
});

test('places east and north points on the expected sides of the center', () => {
  const center = mapMarkerPosition(17.385, 78.487, 17.385, 78.487, 5);
  const east = mapMarkerPosition(17.385, 78.497, 17.385, 78.487, 5);
  const north = mapMarkerPosition(17.395, 78.487, 17.385, 78.487, 5);

  assert.ok(Number.parseFloat(east.left) > Number.parseFloat(center.left));
  assert.ok(Number.parseFloat(north.top) < Number.parseFloat(center.top));
});

test('keeps distant approximate points inside the map bounds', () => {
  const marker = mapMarkerPosition(-70, -170, 17.385, 78.487, 1);

  assert.ok(Number.parseFloat(marker.left) >= 6);
  assert.ok(Number.parseFloat(marker.left) <= 94);
  assert.ok(Number.parseFloat(marker.top) >= 10);
  assert.ok(Number.parseFloat(marker.top) <= 76);
});

test('uses a minimum projection radius for very small searches', () => {
  const marker = mapMarkerPosition(17.385, 78.487, 17.385, 78.487, 0);

  assert.deepEqual(marker, { left: '50%', top: '48%' });
});
