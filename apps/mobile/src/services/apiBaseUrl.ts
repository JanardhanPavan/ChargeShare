type ApiBaseUrlOptions = {
  configuredUrl?: string;
  configuredPort?: string;
  hostUri?: string | null;
  platform: 'web' | 'native';
  development: boolean;
};

export function resolveApiBaseUrl({ configuredUrl, configuredPort, hostUri, platform, development }: ApiBaseUrlOptions): string | null {
  const explicitUrl = configuredUrl?.trim().replace(/\/+$/, '');
  if (explicitUrl) return explicitUrl;
  if (!development) return null;

  const port = parsePort(configuredPort) ?? '8080';
  const host = platform === 'web' ? 'localhost' : parseHost(hostUri);
  if (!host) return null;
  return `http://${host}:${port}/api/v1`;
}

function parseHost(hostUri?: string | null): string | null {
  if (!hostUri?.trim()) return null;
  try {
    const address = hostUri.includes('://') ? hostUri : `http://${hostUri}`;
    return new URL(address).hostname || null;
  } catch {
    return null;
  }
}

function parsePort(port?: string): string | null {
  if (!port?.trim()) return null;
  if (!/^\d{1,5}$/.test(port)) return null;
  const value = Number(port);
  return value >= 1 && value <= 65535 ? String(value) : null;
}
