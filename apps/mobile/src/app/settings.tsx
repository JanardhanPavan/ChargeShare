import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { router } from 'expo-router';
import { SafeAreaView } from 'react-native-safe-area-context';
import PrimaryTabBar from '../components/PrimaryTabBar';
import { useAppearance, useThemeStyles } from '../preferences/Appearance';

const baseStyles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: '#f8faf8' },
  page: { width: '100%', maxWidth: 680, alignSelf: 'center', padding: 22, paddingBottom: 44 },
  back: { color: '#176b4d', fontWeight: '700', paddingVertical: 8 },
  eyebrow: { color: '#176b4d', fontSize: 10, letterSpacing: 1.6, fontWeight: '800', marginTop: 8 },
  heading: { color: '#15251f', fontSize: 28, fontWeight: '800', marginTop: 4 },
  intro: { color: '#68766f', fontSize: 13, lineHeight: 19, marginTop: 6, marginBottom: 18 },
  section: { color: '#15251f', fontSize: 16, fontWeight: '800', marginBottom: 6 },
  card: { backgroundColor: '#fff', borderRadius: 15, borderWidth: 1, borderColor: '#e3eae5', padding: 15, marginBottom: 16 },
  description: { color: '#68766f', fontSize: 12, lineHeight: 18, marginBottom: 9 },
  option: { flexDirection: 'row', alignItems: 'center', borderTopWidth: 1, borderTopColor: '#edf1ee', paddingVertical: 13, gap: 12 },
  radio: { width: 20, height: 20, borderRadius: 10, borderWidth: 1.5, borderColor: '#9aa79f', alignItems: 'center', justifyContent: 'center' },
  radioSelected: { borderColor: '#176b4d' },
  radioDot: { width: 10, height: 10, borderRadius: 5, backgroundColor: '#176b4d' },
  optionCopy: { flex: 1 },
  optionTitle: { color: '#15251f', fontSize: 13, fontWeight: '800' },
  optionDescription: { color: '#68766f', fontSize: 11, lineHeight: 16, marginTop: 2 },
  selected: { color: '#176b4d', fontSize: 10, fontWeight: '800' },
  localNote: { color: '#68766f', fontSize: 11, lineHeight: 17, backgroundColor: '#edf5ef', padding: 11, borderRadius: 10, marginTop: 6 },
  disabledCard: { backgroundColor: '#f4f7f4', borderRadius: 12, padding: 12, marginTop: 10 },
  disabledTitle: { color: '#15251f', fontSize: 12, fontWeight: '800' },
  disabledCopy: { color: '#68766f', fontSize: 11, lineHeight: 16, marginTop: 4 },
});

const OPTIONS = [
  { mode: 'system', title: 'Use device setting', description: 'Follow your phone’s light or dark appearance.' },
  { mode: 'light', title: 'Light', description: 'Use the light appearance in ChargeShare.' },
  { mode: 'dark', title: 'Dark', description: 'Use the dark appearance in ChargeShare.' },
] as const;

export default function SettingsScreen() {
  const { mode, setMode } = useAppearance();
  const styles = useThemeStyles(baseStyles);

  return (
    <SafeAreaView style={styles.safe}>
      <ScrollView contentContainerStyle={styles.page}>
        <Pressable accessibilityRole="button" onPress={() => router.back()}><Text style={styles.back}>‹  Back</Text></Pressable>
        <Text style={styles.eyebrow}>PREFERENCES</Text>
        <Text style={styles.heading}>Settings</Text>
        <Text style={styles.intro}>Choose how ChargeShare looks on this device.</Text>
        <View style={styles.card}>
          <Text style={styles.section}>Appearance</Text>
          <Text style={styles.description}>Your choice applies across the app. ChargeShare saves it locally when platform storage is available.</Text>
          {OPTIONS.map((option) => {
            const selected = mode === option.mode;
            return (
              <Pressable
                key={option.mode}
                accessibilityRole="radio"
                accessibilityState={{ checked: selected }}
                onPress={() => setMode(option.mode)}
                style={styles.option}
              >
                <View style={[styles.radio, selected && styles.radioSelected]}>{selected && <View style={styles.radioDot} />}</View>
                <View style={styles.optionCopy}>
                  <Text style={styles.optionTitle}>{option.title}</Text>
                  <Text style={styles.optionDescription}>{option.description}</Text>
                </View>
                {selected && <Text style={styles.selected}>SELECTED</Text>}
              </Pressable>
            );
          })}
          <Text style={styles.localNote}>Appearance is a local preference. It does not change your operating-system setting or sync to other devices.</Text>
        </View>
        <View style={styles.card}>
          <Text style={styles.section}>Notifications</Text>
          <Text style={styles.description}>Push notification preferences will be available after delivery is connected for Android and iOS.</Text>
          <View style={styles.disabledCard}>
            <Text style={styles.disabledTitle}>Push notifications · In development</Text>
            <Text style={styles.disabledCopy}>Booking status remains available in your account while push delivery is not configured.</Text>
          </View>
        </View>
      </ScrollView>
      <PrimaryTabBar active="account" />
    </SafeAreaView>
  );
}
