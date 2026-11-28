import * as SecureStore from 'expo-secure-store';
import * as LocalAuthentication from 'expo-local-authentication';
import { Platform } from 'react-native';

export type SessionCredentials = {
  accessToken: string;
  refreshToken: string;
  expiresAt: string;
  refreshExpiresAt: string;
};

const SESSION_KEY = 'chargeshare.session-credentials.v2';
const BIOMETRIC_SESSION_KEY = 'chargeshare.biometric-session-gate';
const BIOMETRIC_ENABLED_KEY = 'chargeshare.biometric-sign-in-enabled';
export const SESSION_CHANGE_EVENT = 'chargeshare:session-change';
let unlockedCredentials: SessionCredentials | null = null;

// Keep the browser session on the JS global so every web bundle/module copy
// (including Expo Router's web chunks) reads the same in-memory credentials.
// This deliberately does not persist bearer tokens to localStorage/sessionStorage.
type ChargeShareWebSessionGlobal = typeof globalThis & {
  __chargeshareWebSessionCredentials?: SessionCredentials | null;
};

function getWebSessionCredentials(): SessionCredentials | null {
  return (globalThis as ChargeShareWebSessionGlobal).__chargeshareWebSessionCredentials ?? null;
}

function setWebSessionCredentials(credentials: SessionCredentials | null): void {
  (globalThis as ChargeShareWebSessionGlobal).__chargeshareWebSessionCredentials = credentials;
}

function notifyWebSessionChanged(): void {
  if (Platform.OS === 'web' && typeof window !== 'undefined') {
    window.dispatchEvent(new Event(SESSION_CHANGE_EVENT));
  }
}

export async function readSessionCredentials(): Promise<SessionCredentials | null> {
  if (Platform.OS === 'web') {
    return getWebSessionCredentials();
  }
  if (unlockedCredentials) return unlockedCredentials;
  const raw = await SecureStore.getItemAsync(SESSION_KEY);
  if (!raw) return null;
  try {
    const value: unknown = JSON.parse(raw);
    if (isSessionCredentials(value)) return value;
  } catch {
    // Older access-token-only sessions must sign in again to receive a refresh token.
  }
  return null;
}

export async function readSessionToken(): Promise<string | null> {
  return (await readSessionCredentials())?.accessToken ?? null;
}

export async function saveSessionCredentials(credentials: SessionCredentials): Promise<void> {
  if (Platform.OS === 'web') {
    setWebSessionCredentials(credentials);
    notifyWebSessionChanged();
    return;
  }
  unlockedCredentials = credentials;
  await SecureStore.setItemAsync(SESSION_KEY, JSON.stringify(credentials));
}

export async function clearSessionToken(): Promise<void> {
  if (Platform.OS === 'web') {
    setWebSessionCredentials(null);
    notifyWebSessionChanged();
    return;
  }
  unlockedCredentials = null;
  await SecureStore.deleteItemAsync(SESSION_KEY);
  await SecureStore.deleteItemAsync(BIOMETRIC_SESSION_KEY, {
    requireAuthentication: true,
    authenticationPrompt: 'Confirm sign out of ChargeShare',
  }).catch(() => undefined);
  await SecureStore.deleteItemAsync(BIOMETRIC_ENABLED_KEY);
}

export async function hasBiometricSession(): Promise<boolean> {
  if (Platform.OS === 'web') return false;
  return (await SecureStore.getItemAsync(BIOMETRIC_ENABLED_KEY)) === 'true';
}

export async function biometricLabel(): Promise<string | null> {
  if (Platform.OS === 'web') return null;
  if (!(await LocalAuthentication.hasHardwareAsync()) || !(await LocalAuthentication.isEnrolledAsync())) return null;
  const types = await LocalAuthentication.supportedAuthenticationTypesAsync();
  if (types.includes(LocalAuthentication.AuthenticationType.FACIAL_RECOGNITION)) return Platform.OS === 'ios' ? 'Face ID' : 'face unlock';
  if (types.includes(LocalAuthentication.AuthenticationType.FINGERPRINT)) return Platform.OS === 'ios' ? 'Touch ID' : 'fingerprint';
  return 'device biometrics';
}

export async function enableBiometricSession(_credentials: SessionCredentials): Promise<void> {
  if (Platform.OS === 'web') {
    throw new Error('Device biometrics are not available in this browser. Use Windows Hello passkeys when passkey sign-in is configured.');
  }
  const label = await biometricLabel();
  if (!label) throw new Error('This device has no enrolled Face ID or fingerprint. Set it up in device settings first.');
  await SecureStore.setItemAsync(BIOMETRIC_SESSION_KEY, 'enabled', {
    requireAuthentication: true,
    authenticationPrompt: 'Protect your ChargeShare sign-in',
  });
  await SecureStore.setItemAsync(BIOMETRIC_ENABLED_KEY, 'true');
}

export async function unlockBiometricSession(): Promise<SessionCredentials | null> {
  if (Platform.OS === 'web') return null;
  try {
    const gate = await SecureStore.getItemAsync(BIOMETRIC_SESSION_KEY, {
      requireAuthentication: true,
      authenticationPrompt: 'Use Face ID or fingerprint to unlock ChargeShare',
    });
    if (gate !== 'enabled') return null;
    return await readSessionCredentials();
  } catch {
    return null;
  }
}

function isSessionCredentials(value: unknown): value is SessionCredentials {
  if (typeof value !== 'object' || value === null) return false;
  const session = value as Record<string, unknown>;
  return typeof session.accessToken === 'string' && typeof session.refreshToken === 'string' &&
    typeof session.expiresAt === 'string' && typeof session.refreshExpiresAt === 'string';
}
