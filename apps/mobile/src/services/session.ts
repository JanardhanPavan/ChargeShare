import * as SecureStore from 'expo-secure-store';
import * as LocalAuthentication from 'expo-local-authentication';
import { Platform } from 'react-native';

const SESSION_KEY = 'chargeshare.access-token';
const BIOMETRIC_SESSION_KEY = 'chargeshare.biometric-access-token';
const BIOMETRIC_ENABLED_KEY = 'chargeshare.biometric-sign-in-enabled';
let unlockedSessionToken: string | null = null;

export async function readSessionToken(): Promise<string | null> {
  return unlockedSessionToken ?? SecureStore.getItemAsync(SESSION_KEY);
}

export async function saveSessionToken(token: string): Promise<void> {
  unlockedSessionToken = token;
  await SecureStore.setItemAsync(SESSION_KEY, token);
}

export async function clearSessionToken(): Promise<void> {
  unlockedSessionToken = null;
  await SecureStore.deleteItemAsync(SESSION_KEY);
  await SecureStore.deleteItemAsync(BIOMETRIC_SESSION_KEY, { requireAuthentication: true, authenticationPrompt: 'Confirm sign out of ChargeShare' }).catch(() => undefined);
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

export async function enableBiometricSession(token: string): Promise<void> {
  const label = await biometricLabel();
  if (!label) throw new Error('This device has no enrolled Face ID or fingerprint. Set it up in device settings first.');
  await SecureStore.setItemAsync(BIOMETRIC_SESSION_KEY, token, {
    requireAuthentication: true,
    authenticationPrompt: 'Protect your ChargeShare sign-in',
  });
  await SecureStore.setItemAsync(BIOMETRIC_ENABLED_KEY, 'true');
  unlockedSessionToken = token;
  await SecureStore.deleteItemAsync(SESSION_KEY);
}

export async function unlockBiometricSession(): Promise<string | null> {
  try {
    const token = await SecureStore.getItemAsync(BIOMETRIC_SESSION_KEY, {
      requireAuthentication: true,
      authenticationPrompt: 'Use Face ID or fingerprint to unlock ChargeShare',
    });
    unlockedSessionToken = token;
    return token;
  } catch {
    return null;
  }
}
