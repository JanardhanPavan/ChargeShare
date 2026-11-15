export type AppearanceMode = 'system' | 'light' | 'dark';

const STORAGE_KEY = 'chargeshare.appearance.mode';

export async function readAppearanceMode(): Promise<AppearanceMode | null> {
  try {
    const saved = typeof window === 'undefined' ? null : window.localStorage.getItem(STORAGE_KEY);
    return isAppearanceMode(saved) ? saved : null;
  } catch {
    return null;
  }
}

export async function writeAppearanceMode(mode: AppearanceMode): Promise<void> {
  try {
    if (typeof window !== 'undefined') window.localStorage.setItem(STORAGE_KEY, mode);
  } catch {
    // Appearance remains active for this session if browser persistence is unavailable.
  }
}

function isAppearanceMode(value: string | null): value is AppearanceMode {
  return value === 'system' || value === 'light' || value === 'dark';
}
