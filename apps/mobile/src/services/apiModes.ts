export function resolveDevelopmentMockPayments(development: boolean, configuredFlag?: string): boolean {
  return development && configuredFlag === 'true';
}
