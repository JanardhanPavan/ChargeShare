import { Stack } from 'expo-router';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { StatusBar } from 'expo-status-bar';
import { AppearanceProvider, useAppearance } from '../preferences/Appearance';

export default function RootLayout() {
  return (
    <AppearanceProvider>
      <SafeAreaProvider>
        <AppNavigator />
      </SafeAreaProvider>
    </AppearanceProvider>
  );
}

function AppNavigator() {
  const { isDark } = useAppearance();
  return (
    <>
      <StatusBar style={isDark ? 'light' : 'dark'} />
      <Stack screenOptions={{ headerShown: false }} />
    </>
  );
}
