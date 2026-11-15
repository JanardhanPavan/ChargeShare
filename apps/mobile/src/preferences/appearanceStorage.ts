import * as SecureStore from 'expo-secure-store';

export type AppearanceMode = 'system' | 'light' | 'dark';

const STORAGE_KEY = 'chargeshare.appearance.mode';

export async function readAppearanceMode(): Promise<AppearanceMode | null> {
  try {
    const saved = await SecureStore.getItemAsync(STORAGE_KEY);
    return isAppearanceMode(saved) ? saved : null;
  } catch {
    return null;
  }
}

export async function writeAppearanceMode(mode: AppearanceMode): Promise<void> {
  try {
    await SecureStore.setItemAsync(STORAGE_KEY, mode);
  } catch {
    // Appearance remains active for this session if secure storage is unavailable.
  }
}

function isAppearanceMode(value: string | null): value is AppearanceMode {
  return value === 'system' || value === 'light' || value === 'dark';
}
