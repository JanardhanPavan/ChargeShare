// SecureStore is native-only. Web sessions remain in memory and are cleared on reload.
let webSessionToken: string | null = null;

export async function readSessionToken(): Promise<string | null> {
  return webSessionToken;
}

export async function saveSessionToken(token: string): Promise<void> {
  webSessionToken = token;
}

export async function clearSessionToken(): Promise<void> {
  webSessionToken = null;
}

export async function hasBiometricSession(): Promise<boolean> {
  return false;
}

export async function biometricLabel(): Promise<string | null> {
  return null;
}

export async function enableBiometricSession(_token: string): Promise<void> {
  throw new Error('Device biometrics are not available in this browser. Use Windows Hello passkeys when passkey sign-in is configured.');
}

export async function unlockBiometricSession(): Promise<string | null> {
  return null;
}
