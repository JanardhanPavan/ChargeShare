import type { SessionCredentials } from './session';

// Browser sessions stay in memory and are cleared on reload.
let webSessionCredentials: SessionCredentials | null = null;

export async function readSessionCredentials(): Promise<SessionCredentials | null> {
  return webSessionCredentials;
}

export async function readSessionToken(): Promise<string | null> {
  return webSessionCredentials?.accessToken ?? null;
}

export async function saveSessionCredentials(credentials: SessionCredentials): Promise<void> {
  webSessionCredentials = credentials;
}

export async function clearSessionToken(): Promise<void> {
  webSessionCredentials = null;
}

export async function hasBiometricSession(): Promise<boolean> {
  return false;
}

export async function biometricLabel(): Promise<string | null> {
  return null;
}

export async function enableBiometricSession(_credentials: SessionCredentials): Promise<void> {
  throw new Error('Device biometrics are not available in this browser. Use Windows Hello passkeys when passkey sign-in is configured.');
}

export async function unlockBiometricSession(): Promise<SessionCredentials | null> {
  return null;
}
