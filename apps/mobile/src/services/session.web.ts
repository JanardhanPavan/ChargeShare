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
