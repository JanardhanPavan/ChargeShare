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
let unlockedCredentials: SessionCredentials | null = null;

export async function readSessionCredentials(): Promise<SessionCredentials | null> {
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
  unlockedCredentials = credentials;
  await SecureStore.setItemAsync(SESSION_KEY, JSON.stringify(credentials));
}

export async function clearSessionToken(): Promise<void> {
  unlockedCredentials = null;
  await SecureStore.deleteItemAsync(SESSION_KEY);
  await SecureStore.deleteItemAsync(BIOMETRIC_SESSION_KEY, {
    requireAuthentication: true,
    authenticationPrompt: 'Confirm sign out of ChargeShare',
  }).catch(() => undefined);
  await SecureStore.deleteItemAsync(BIOMETRIC_ENABLED_KEY);
}

export async function hasBiometricSession(): Promise<boolean> {
  return (await SecureStore.getItemAsync(BIOMETRIC_ENABLED_KEY)) === 'true';
}

export async function biometricLabel(): Promise<string | null> {
  if (!(await LocalAuthentication.hasHardwareAsync()) || !(await LocalAuthentication.isEnrolledAsync())) return null;
  const types = await LocalAuthentication.supportedAuthenticationTypesAsync();
  if (types.includes(LocalAuthentication.AuthenticationType.FACIAL_RECOGNITION)) return Platform.OS === 'ios' ? 'Face ID' : 'face unlock';
  if (types.includes(LocalAuthentication.AuthenticationType.FINGERPRINT)) return Platform.OS === 'ios' ? 'Touch ID' : 'fingerprint';
  return 'device biometrics';
}

export async function enableBiometricSession(_credentials: SessionCredentials): Promise<void> {
  const label = await biometricLabel();
  if (!label) throw new Error('This device has no enrolled Face ID or fingerprint. Set it up in device settings first.');
  await SecureStore.setItemAsync(BIOMETRIC_SESSION_KEY, 'enabled', {
    requireAuthentication: true,
    authenticationPrompt: 'Protect your ChargeShare sign-in',
  });
  await SecureStore.setItemAsync(BIOMETRIC_ENABLED_KEY, 'true');
}

export async function unlockBiometricSession(): Promise<SessionCredentials | null> {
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
