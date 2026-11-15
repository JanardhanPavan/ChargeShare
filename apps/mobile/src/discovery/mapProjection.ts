export function mapMarkerPosition(
  latitude: number,
  longitude: number,
  centerLatitude: number,
  centerLongitude: number,
  radiusKm: number,
) {
  const safeRadius = Math.max(radiusKm, 0.5);
  const longitudeKm = (longitude - centerLongitude) * 111.32 * Math.cos(centerLatitude * Math.PI / 180);
  const latitudeKm = (latitude - centerLatitude) * 110.57;
  const x = clamp(0.5 + longitudeKm / (safeRadius * 2) * 0.82, 0.06, 0.94);
  const y = clamp(0.48 - latitudeKm / (safeRadius * 2) * 0.82, 0.1, 0.76);
  return { left: `${x * 100}%`, top: `${y * 100}%` } as const;
}

function clamp(value: number, minimum: number, maximum: number) {
  return Math.min(maximum, Math.max(minimum, value));
}
