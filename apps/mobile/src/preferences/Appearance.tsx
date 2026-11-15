import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { Appearance, Platform, useColorScheme } from 'react-native';
import * as SecureStore from 'expo-secure-store';

export type AppearanceMode = 'system' | 'light' | 'dark';

type AppearanceContextValue = {
  mode: AppearanceMode;
  isDark: boolean;
  setMode: (mode: AppearanceMode) => void;
};

const STORAGE_KEY = 'chargeshare.appearance.mode';
const AppearanceContext = createContext<AppearanceContextValue | null>(null);

export function AppearanceProvider({ children }: { children: ReactNode }) {
  const systemScheme = useColorScheme();
  const [mode, setModeState] = useState<AppearanceMode>('system');
  const isDark = mode === 'dark' || (mode === 'system' && systemScheme === 'dark');

  useEffect(() => {
    void readMode().then((savedMode) => { if (savedMode) setModeState(savedMode); });
  }, []);

  useEffect(() => {
    if (Platform.OS !== 'web') Appearance.setColorScheme(mode === 'system' ? 'auto' : mode);
  }, [mode]);

  const value = useMemo<AppearanceContextValue>(() => ({
    mode,
    isDark,
    setMode: (nextMode) => {
      setModeState(nextMode);
      void writeMode(nextMode);
    },
  }), [isDark, mode]);

  return <AppearanceContext.Provider value={value}>{children}</AppearanceContext.Provider>;
}

export function useAppearance() {
  const value = useContext(AppearanceContext);
  if (!value) throw new Error('useAppearance must be used inside AppearanceProvider.');
  return value;
}

type StyleMap = Record<string, unknown>;

export function useThemeStyles<T extends StyleMap>(lightStyles: T): T {
  const { isDark } = useAppearance();
  return useMemo(() => isDark ? recolor(lightStyles) as T : lightStyles, [isDark, lightStyles]);
}

async function readMode(): Promise<AppearanceMode | null> {
  try {
    const saved = Platform.OS === 'web'
      ? (typeof window === 'undefined' ? null : window.localStorage.getItem(STORAGE_KEY))
      : await SecureStore.getItemAsync(STORAGE_KEY);
    return saved === 'system' || saved === 'light' || saved === 'dark' ? saved : null;
  } catch {
    return null;
  }
}

async function writeMode(mode: AppearanceMode) {
  try {
    if (Platform.OS === 'web') {
      if (typeof window !== 'undefined') window.localStorage.setItem(STORAGE_KEY, mode);
    } else {
      await SecureStore.setItemAsync(STORAGE_KEY, mode);
    }
  } catch {
    // Appearance remains active for this session even if local persistence is unavailable.
  }
}

function recolor(value: unknown, property = ''): unknown {
  if (Array.isArray(value)) return value.map((item) => recolor(item, property));
  if (!value || typeof value !== 'object') {
    if (typeof value !== 'string') return value;
    if (property.toLowerCase().includes('background') && value.startsWith('rgba(255,255,255,')) {
      return value.replace('rgba(255,255,255,', 'rgba(27,39,32,');
    }
    if (!value.startsWith('#')) return value;
    const replacement = property === 'color' ? DARK_TEXT[value.toLowerCase()]
      : property.toLowerCase().includes('border') ? DARK_BORDER[value.toLowerCase()]
      : property.toLowerCase().includes('background') ? DARK_SURFACE[value.toLowerCase()]
      : undefined;
    return replacement ?? value;
  }
  return Object.fromEntries(Object.entries(value).map(([key, item]) => [key, recolor(item, key)]));
}

const DARK_TEXT: Record<string, string> = {
  '#15251f': '#edf4ef', '#43534b': '#c5d1c8', '#425249': '#c5d1c8', '#47564d': '#c5d1c8',
  '#176b4d': '#8de0ad', '#5e6c64': '#b3c0b7', '#68766f': '#aab8ae', '#76541d': '#f2cb7c', '#806b46': '#d8c394',
  '#85611f': '#f2cb7c', '#873a33': '#ffaaa0', '#89651f': '#f2cb7c', '#8a641f': '#f2cb7c',
  '#8b514a': '#ffaaa0', '#8b8170': '#c5bca9', '#8c4b17': '#ffbd83', '#8d9a92': '#aab8ae',
  '#93651b': '#f2cb7c', '#986b20': '#f2cb7c', '#9a4d18': '#ffbd83', '#a23d38': '#ffaaa0',
  '#a33e35': '#ffaaa0', '#a43b35': '#ffaaa0', '#286d4c': '#9de2b6', '#28764f': '#9de2b6',
  '#4f8a67': '#9de2b6', '#c7cfc9': '#afbbb3', '#c8e6d1': '#c8e6d1', '#d7e6dc': '#d7e6dc',
  '#d6e6d5': '#d6e6d5', '#d8bd86': '#d8bd86', '#d9e8d7': '#d9e8d7', '#fff': '#fff',
};

const DARK_BORDER: Record<string, string> = {
  '#dfe7e1': '#39483f', '#dfe8df': '#39483f', '#e2e6db': '#39483f', '#e2eae4': '#39483f',
  '#e3eae5': '#39483f', '#e4ebe6': '#39483f', '#e5ece7': '#39483f', '#e6eee5': '#39483f',
  '#e7ede8': '#39483f', '#cce5d4': '#3a624a', '#eed6d3': '#68403b', '#f0d0cc': '#68403b',
  '#f0dfbf': '#695534', '#f1dfb9': '#695534', '#d8bd86': '#806943', '#d39318': '#b3832d',
};

const DARK_SURFACE: Record<string, string> = {
  '#f8faf8': '#111a14', '#fff': '#1b2720', '#fbfdfb': '#1b2720', '#fffafa': '#2b211f',
  '#edf5ef': '#263a2d', '#edf4ef': '#263a2d', '#edf1ee': '#26302a', '#edf8f1': '#24392d',
  '#e8f4ed': '#263a2d', '#e8f4ec': '#263a2d', '#eff5f1': '#26342b', '#f0f3f1': '#26302a',
  '#f1f3f1': '#26302a', '#f4f7f4': '#202b24', '#f5f8f5': '#202b24',
  '#fff0ee': '#392422', '#fff2df': '#382e1e', '#fff5e2': '#382e1e', '#fff6e6': '#382e1e',
  '#fff7e8': '#382e1e', '#e3eae5': '#202b24', '#e5ece7': '#202b24', '#e7ede8': '#202b24',
  '#e2eae4': '#202b24', '#e4ebe6': '#202b24', '#e6eee5': '#202b24', '#c8e6d1': '#263a2d',
  '#d6e6d5': '#2c4233', '#d9e8d7': '#2c4233', '#f7f7ef': '#33443a',
};
