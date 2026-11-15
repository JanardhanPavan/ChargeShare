import { Slot } from 'expo-router';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { StatusBar } from 'expo-status-bar';
import { AppearanceProvider, useAppearance } from '../preferences/Appearance';

export default function WebRootLayout() {
  return (
    <AppearanceProvider>
      <SafeAreaProvider>
        <WebNavigator />
      </SafeAreaProvider>
    </AppearanceProvider>
  );
}

function WebNavigator() {
  const { isDark } = useAppearance();
  return (
    <>
      <StatusBar style={isDark ? 'light' : 'dark'} />
      <Slot />
    </>
  );
}
