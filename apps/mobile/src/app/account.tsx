import { useCallback, useEffect, useState } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { router } from 'expo-router';
import { SafeAreaView } from 'react-native-safe-area-context';

import {
  api,
  ApiError,
  type GarageVehicle,
  type Manufacturer,
  type Profile,
  type VehicleModel,
  type VehicleModelYear,
  type VehicleVariant,
} from '@/services/api';
import { clearSessionToken, readSessionToken, saveSessionToken } from '@/services/session';
import PrimaryTabBar from '../components/PrimaryTabBar';
import { useThemeStyles } from '../preferences/Appearance';

type PickerStep = 'manufacturer' | 'model' | 'variant' | 'year' | null;

const INK = '#15251f';
const MUTED = '#68766f';
const GREEN = '#176b4d';

export default function AccountScreen() {
  const styles = useThemeStyles(baseStyles);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [token, setToken] = useState<string | null>(null);
  const [profile, setProfile] = useState<Profile | null>(null);
  const [vehicles, setVehicles] = useState<GarageVehicle[]>([]);
  const [phone, setPhone] = useState('+91');
  const [challengeId, setChallengeId] = useState<string | null>(null);
  const [developmentCode, setDevelopmentCode] = useState<string | null>(null);
  const [code, setCode] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [pickerStep, setPickerStep] = useState<PickerStep>(null);
  const [manufacturers, setManufacturers] = useState<Manufacturer[]>([]);
  const [models, setModels] = useState<VehicleModel[]>([]);
  const [variants, setVariants] = useState<VehicleVariant[]>([]);
  const [years, setYears] = useState<VehicleModelYear[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [deleteConfirmation, setDeleteConfirmation] = useState('');
  const [accountDeleted, setAccountDeleted] = useState(false);

  const refreshVehicles = useCallback(async (accessToken: string) => {
    setVehicles(await api.getVehicles(accessToken));
  }, []);

  const loadAccount = useCallback(async (accessToken: string) => {
    const currentProfile = await api.getProfile(accessToken);
    setToken(accessToken);
    setProfile(currentProfile);
    setDisplayName(currentProfile.displayName ?? '');
    await refreshVehicles(accessToken);
  }, [refreshVehicles]);

  useEffect(() => {
    let mounted = true;
    void (async () => {
      const savedToken = await readSessionToken();
      if (savedToken) {
        try {
          await loadAccount(savedToken);
        } catch (cause) {
          if (cause instanceof ApiError && cause.status === 401) {
            await clearSessionToken();
          } else if (mounted) {
            setError(errorMessage(cause));
          }
        }
      }
      if (mounted) setLoading(false);
    })();
    return () => { mounted = false; };
  }, [loadAccount]);

  async function requestCode() {
    setBusy(true);
    setError(null);
    try {
      const challenge = await api.startOtp(phone.trim());
      setChallengeId(challenge.challengeId);
      setDevelopmentCode(challenge.developmentCode);
      setCode('');
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function verifyCode() {
    if (!challengeId) return;
    setBusy(true);
    setError(null);
    try {
      const session = await api.verifyOtp(challengeId, code.trim());
      await saveSessionToken(session.accessToken);
      await loadAccount(session.accessToken);
      setChallengeId(null);
      setDevelopmentCode(null);
      setCode('');
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function updateProfile() {
    if (!token) return;
    setBusy(true);
    setError(null);
    try {
      setProfile(await api.updateProfile(token, displayName.trim()));
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function signOut() {
    const currentToken = token;
    setBusy(true);
    setError(null);
    try {
      if (currentToken) await api.logout(currentToken);
    } catch (cause) {
      setError(`Signed out on this device. The server could not revoke the session: ${errorMessage(cause)}`);
    } finally {
      await clearSessionToken();
      setToken(null);
      setProfile(null);
      setVehicles([]);
      setPickerStep(null);
      setBusy(false);
    }
  }

  async function deleteAccount() {
    if (!token || deleteConfirmation !== 'DELETE') return;
    setBusy(true);
    setError(null);
    try {
      await api.deleteAccount(token);
      await clearSessionToken();
      setToken(null);
      setProfile(null);
      setVehicles([]);
      setAccountDeleted(true);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function openVehiclePicker() {
    setBusy(true);
    setError(null);
    try {
      const page = await api.getVehicleManufacturers();
      setManufacturers(page.items);
      setPickerStep('manufacturer');
      if (!page.items.length) setError('The catalogue has no vehicle manufacturers yet. Add verified catalogue data before registering a vehicle.');
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function chooseManufacturer(manufacturer: Manufacturer) {
    setBusy(true);
    setError(null);
    try {
      const page = await api.getVehicleModels(manufacturer.id);
      setModels(page.items);
      setPickerStep('model');
      if (!page.items.length) setError('No vehicle models are listed for this manufacturer yet.');
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function chooseModel(model: VehicleModel) {
    setBusy(true);
    setError(null);
    try {
      const page = await api.getVehicleVariants(model.id);
      setVariants(page.items);
      setPickerStep('variant');
      if (!page.items.length) setError('No variants are listed for this model yet.');
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function chooseVariant(variant: VehicleVariant) {
    setBusy(true);
    setError(null);
    try {
      const page = await api.getVehicleModelYears(variant.id);
      setYears(page.items);
      setPickerStep('year');
      if (!page.items.length) setError('No model years are listed for this variant yet.');
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function chooseYear(year: VehicleModelYear) {
    if (!token) return;
    setBusy(true);
    setError(null);
    try {
      await api.addVehicle(token, year.id);
      await refreshVehicles(token);
      setPickerStep(null);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function removeVehicle(vehicleId: string) {
    if (!token) return;
    setBusy(true);
    setError(null);
    try {
      await api.removeVehicle(token, vehicleId);
      await refreshVehicles(token);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  return (
    <SafeAreaView style={styles.safeArea}>
      <ScrollView contentContainerStyle={styles.page} keyboardShouldPersistTaps="handled">
        <View style={styles.header}>
          <Pressable accessibilityRole="button" accessibilityLabel="Back to charger discovery" onPress={() => router.back()} style={styles.backButton}>
            <Text style={styles.backText}>‹</Text>
          </Pressable>
          <View style={styles.headerCopy}>
            <Text style={styles.eyebrow}>CHARGESHARE</Text>
            <Text style={styles.heading}>Your account</Text>
          </View>
          <Pressable accessibilityRole="button" accessibilityLabel="Open settings" onPress={() => router.push('/settings')} style={styles.settingsButton}>
            <Text style={styles.settingsButtonText}>Settings</Text>
          </Pressable>
        </View>

        {!loading && !profile && (
          <View style={styles.welcomeCard}>
            <View style={styles.welcomeTop}>
              <View style={styles.welcomeMark}><Text style={styles.welcomeGlyph}>⚡</Text></View>
              <Text style={styles.welcomeEyebrow}>CHARGE TOGETHER</Text>
            </View>
            <Text style={styles.welcomeTitle}>A better way to find a charge.</Text>
            <Text style={styles.welcomeCopy}>Add your EV, check charger compatibility, and request a time from a local host.</Text>
            <View style={styles.stepsRow}>
              <View style={styles.stepItem}>
                <Text style={styles.stepNumber}>01</Text>
                <Text style={styles.stepLabel}>Sign in</Text>
              </View>
              <View style={styles.stepLine} />
              <View style={styles.stepItem}>
                <Text style={styles.stepNumber}>02</Text>
                <Text style={styles.stepLabel}>Add your EV</Text>
              </View>
              <View style={styles.stepLine} />
              <View style={styles.stepItem}>
                <Text style={styles.stepNumber}>03</Text>
                <Text style={styles.stepLabel}>Explore</Text>
              </View>
            </View>
          </View>
        )}

        {loading ? (
          <View style={styles.loading}><ActivityIndicator color={GREEN} /><Text style={styles.muted}>Checking your session…</Text></View>
        ) : profile ? (
          <>
            <View style={styles.card}>
              <Text style={styles.sectionTitle}>Profile</Text>
              <Text style={styles.muted}>{profile.phoneE164}</Text>
              <Text style={styles.verificationNote}>
                {profile.phoneVerifiedAt ? 'Phone OTP completed · identity has not been verified' : 'Phone ownership has not been verified'}
              </Text>
              <Text style={styles.fieldLabel}>Display name</Text>
              <TextInput accessibilityLabel="Display name" value={displayName} onChangeText={setDisplayName} maxLength={120} style={styles.input} placeholder="Your name" />
              <ActionButton title="Save profile" onPress={() => void updateProfile()} disabled={busy || !displayName.trim()} />
            </View>

            <View style={styles.card}>
              <View style={styles.sectionHeader}>
                <View><Text style={styles.sectionTitle}>My vehicles</Text><Text style={styles.muted}>Linked to catalogue records</Text></View>
                <ActionButton title="Add vehicle" onPress={() => void openVehiclePicker()} disabled={busy} compact />
              </View>
              {vehicles.length ? vehicles.map((vehicle) => (
                <View key={vehicle.id} style={styles.vehicleRow}>
                  <View style={styles.vehicleCopy}>
                    <Text style={styles.vehicleName}>{vehicle.label || `${vehicle.modelYear} ${vehicle.model}`}</Text>
                    <Text style={styles.muted}>{vehicle.manufacturer} · {vehicle.variant} · {vehicle.catalogueStatus.toLowerCase()}</Text>
                  </View>
                  <Pressable accessibilityRole="button" accessibilityLabel={`Remove ${vehicle.label || vehicle.model}`} disabled={busy} onPress={() => void removeVehicle(vehicle.id)} style={styles.removeButton}>
                    <Text style={styles.removeText}>Remove</Text>
                  </Pressable>
                </View>
              )) : (
                <View style={styles.garageEmpty}>
                  <View style={styles.garageEmptyMark}><Text style={styles.garageEmptyGlyph}>↗</Text></View>
                  <Text style={styles.garageEmptyTitle}>Your garage is ready for an EV</Text>
                  <Text style={styles.emptyCopy}>Add a vehicle from the catalogue so compatibility can be checked before you request a charger.</Text>
                </View>
              )}

              {pickerStep && (
                <View style={styles.picker}>
                  <View style={styles.sectionHeader}>
                    <Text style={styles.pickerTitle}>Choose {pickerStep === 'year' ? 'model year' : pickerStep}</Text>
                    <Pressable accessibilityRole="button" onPress={() => setPickerStep(null)}><Text style={styles.removeText}>Cancel</Text></Pressable>
                  </View>
                  {pickerStep === 'manufacturer' && manufacturers.map((item) => <Choice key={item.id} label={item.displayName} onPress={() => void chooseManufacturer(item)} />)}
                  {pickerStep === 'model' && models.map((item) => <Choice key={item.id} label={`${item.displayName} · ${item.category.toLowerCase().replaceAll('_', ' ')}`} onPress={() => void chooseModel(item)} />)}
                  {pickerStep === 'variant' && variants.map((item) => <Choice key={item.id} label={item.displayName} onPress={() => void chooseVariant(item)} />)}
                  {pickerStep === 'year' && years.map((item) => <Choice key={item.id} label={`${item.modelYear} · ${item.catalogueStatus.toLowerCase()}`} onPress={() => void chooseYear(item)} />)}
                  {busy && <ActivityIndicator color={GREEN} style={styles.inlineSpinner} />}
                </View>
              )}
            </View>
            {profile.roles.includes('ADMIN') && (
              <ActionButton title="Staff review queue" onPress={() => router.push('/admin')} disabled={busy} secondary />
            )}
            <ActionButton title="Contact support" onPress={() => router.push('/support')} disabled={busy} secondary />
            <ActionButton title="Sign out" onPress={() => void signOut()} disabled={busy} secondary />
            <View style={styles.deleteCard}>
              <Text style={styles.deleteTitle}>Delete account</Text>
              <Text style={styles.bodyCopy}>This permanently removes your profile and deactivates your charger listings. Active bookings, unresolved payment reconciliation, or disputes must be resolved first. Financial and audit history may be retained in pseudonymized form where needed.</Text>
              <Text style={styles.fieldLabel}>Type DELETE to confirm</Text>
              <TextInput accessibilityLabel="Type DELETE to confirm account deletion" autoCapitalize="characters" value={deleteConfirmation} onChangeText={setDeleteConfirmation} style={styles.input} placeholder="DELETE" />
              <ActionButton title="Permanently delete account" onPress={() => void deleteAccount()} disabled={busy || deleteConfirmation !== 'DELETE'} danger />
            </View>
          </>
        ) : (
          <View style={styles.card}>
            <View style={styles.signInHeading}>
              <View style={styles.signInStep}><Text style={styles.signInStepText}>{challengeId ? '02' : '01'}</Text></View>
              <View style={styles.signInHeadingCopy}>
                <Text style={styles.sectionTitle}>{challengeId ? 'Check your phone' : 'Get started with your number'}</Text>
                <Text style={styles.muted}>{challengeId ? 'Enter the local test code to continue.' : 'We’ll use this to keep your requests together.'}</Text>
              </View>
            </View>
            {!challengeId ? (
              <>
                <Text style={styles.fieldLabel}>Phone number</Text>
                <TextInput accessibilityLabel="Phone number in E.164 format" autoComplete="tel" keyboardType="phone-pad" value={phone} onChangeText={setPhone} style={styles.input} placeholder="+919876543210" />
                <Text style={styles.inputHint}>Include country code, for example +91.</Text>
                <ActionButton title={busy ? 'Sending code…' : 'Continue'} onPress={() => void requestCode()} disabled={busy || !phone.trim()} />
              </>
            ) : (
              <>
                {developmentCode && <View style={styles.devCode}><Text style={styles.devCodeLabel}>LOCAL TEST CODE · NOT SMS</Text><Text selectable style={styles.devCodeValue}>{developmentCode}</Text><Text style={styles.devCodeHint}>Development-only code. It does not verify real-world identity.</Text></View>}
                <Text style={styles.fieldLabel}>Six-digit code</Text>
                <TextInput accessibilityLabel="Six-digit sign-in code" autoComplete="one-time-code" keyboardType="number-pad" maxLength={6} value={code} onChangeText={(value) => setCode(value.replace(/[^0-9]/g, ''))} style={[styles.input, styles.codeInput]} placeholder="000000" />
                <ActionButton title={busy ? 'Verifying…' : 'Verify and continue'} onPress={() => void verifyCode()} disabled={busy || code.length !== 6} />
                <Pressable accessibilityRole="button" onPress={() => { setChallengeId(null); setDevelopmentCode(null); setCode(''); }} style={styles.textButton}><Text style={styles.textButtonLabel}>Use another number</Text></Pressable>
              </>
            )}
          </View>
        )}

        {error && <View accessibilityRole="alert" style={styles.errorBox}><Text style={styles.errorText}>{error}</Text></View>}
        {accountDeleted && <View accessibilityRole="alert" style={styles.successBox}><Text style={styles.successText}>Your account has been deleted and you have been signed out.</Text></View>}
        <View style={styles.footer}><Text style={styles.footerText}>Never use development OTP outside a local development environment.</Text></View>
      </ScrollView>
      <PrimaryTabBar active="account" />
    </SafeAreaView>
  );
}

function Choice({ label, onPress }: { label: string; onPress: () => void }) {
  const styles = useThemeStyles(baseStyles);
  return <Pressable accessibilityRole="button" onPress={onPress} style={styles.choice}><Text style={styles.choiceText}>{label}</Text><Text style={styles.choiceArrow}>›</Text></Pressable>;
}

function ActionButton({ title, onPress, disabled, secondary, compact, danger }: {
  title: string;
  onPress: () => void;
  disabled?: boolean;
  secondary?: boolean;
  compact?: boolean;
  danger?: boolean;
}) {
  const styles = useThemeStyles(baseStyles);
  return (
    <Pressable accessibilityRole="button" disabled={disabled} onPress={onPress} style={[styles.action, secondary && styles.actionSecondary, danger && styles.actionDanger, compact && styles.actionCompact, disabled && styles.actionDisabled]}>
      <Text style={[styles.actionText, secondary && styles.actionSecondaryText, compact && styles.actionCompactText]}>{title}</Text>
    </Pressable>
  );
}

function errorMessage(cause: unknown): string {
  if (cause instanceof Error) return cause.message;
  return 'Something went wrong. Please try again.';
}

const baseStyles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: '#f8faf8' },
  page: { paddingHorizontal: 22, paddingTop: 12, paddingBottom: 40, width: '100%', maxWidth: 680, alignSelf: 'center', gap: 14 },
  header: { flexDirection: 'row', alignItems: 'center', gap: 12, marginBottom: 4 },
  backButton: { width: 42, height: 42, borderRadius: 14, backgroundColor: '#fff', borderWidth: 1, borderColor: '#e4ebe6', alignItems: 'center', justifyContent: 'center' },
  backText: { fontSize: 31, color: GREEN, lineHeight: 34 },
  headerCopy: { flex: 1 },
  settingsButton: { minHeight: 40, paddingHorizontal: 10, borderRadius: 12, backgroundColor: '#fff', borderWidth: 1, borderColor: '#e4ebe6', alignItems: 'center', justifyContent: 'center' },
  settingsButtonText: { color: GREEN, fontSize: 11, fontWeight: '800' },
  eyebrow: { color: GREEN, fontSize: 10, letterSpacing: 1.7, fontWeight: '800', marginBottom: 3 },
  heading: { color: INK, fontSize: 26, fontWeight: '800', letterSpacing: -0.5 },
  welcomeCard: { padding: 18, borderRadius: 21, backgroundColor: '#173f31', overflow: 'hidden' },
  welcomeTop: { flexDirection: 'row', alignItems: 'center', gap: 8, marginBottom: 14 },
  welcomeMark: { width: 27, height: 27, borderRadius: 9, backgroundColor: '#c8e6d1', alignItems: 'center', justifyContent: 'center' },
  welcomeGlyph: { color: '#173f31', fontSize: 14, fontWeight: '800' },
  welcomeEyebrow: { color: '#c8e6d1', fontSize: 9, letterSpacing: 1.5, fontWeight: '800' },
  welcomeTitle: { color: '#fff', fontSize: 23, lineHeight: 28, fontWeight: '800', letterSpacing: -0.4, maxWidth: 340 },
  welcomeCopy: { color: '#d7e6dc', fontSize: 12, lineHeight: 18, marginTop: 7, maxWidth: 390 },
  stepsRow: { flexDirection: 'row', alignItems: 'center', marginTop: 19 },
  stepItem: { alignItems: 'center', minWidth: 53, gap: 4 },
  stepNumber: { color: '#c8e6d1', fontSize: 9, fontWeight: '800', letterSpacing: 0.7 },
  stepLabel: { color: '#fff', fontSize: 9, fontWeight: '700' },
  stepLine: { flex: 1, height: 1, backgroundColor: '#527362', marginHorizontal: 5, marginBottom: 12 },
  signInHeading: { flexDirection: 'row', alignItems: 'center', gap: 11, marginBottom: 5 },
  signInStep: { width: 35, height: 35, borderRadius: 12, backgroundColor: '#edf5ef', alignItems: 'center', justifyContent: 'center' },
  signInStepText: { color: GREEN, fontSize: 11, fontWeight: '800' },
  signInHeadingCopy: { flex: 1 },
  card: { backgroundColor: '#fff', borderColor: '#e5ece7', borderWidth: 1, borderRadius: 18, padding: 17, gap: 9 },
  sectionTitle: { color: INK, fontSize: 18, fontWeight: '800' },
  sectionHeader: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
  muted: { color: MUTED, fontSize: 12, marginTop: 3 },
  verificationNote: { color: '#8a641f', backgroundColor: '#fff6e6', borderRadius: 10, overflow: 'hidden', paddingVertical: 8, paddingHorizontal: 10, fontSize: 11, fontWeight: '700', marginVertical: 3 },
  bodyCopy: { color: MUTED, fontSize: 13, lineHeight: 19, marginTop: 2 },
  fieldLabel: { color: INK, fontSize: 12, fontWeight: '700', marginTop: 7 },
  input: { height: 48, borderColor: '#dfe7e1', borderWidth: 1, borderRadius: 12, backgroundColor: '#fbfdfb', paddingHorizontal: 13, color: INK, fontSize: 15 },
  inputHint: { color: MUTED, fontSize: 10, marginTop: -4, marginBottom: 3 },
  codeInput: { letterSpacing: 5, fontWeight: '800', maxWidth: 210 },
  action: { minHeight: 46, borderRadius: 13, backgroundColor: GREEN, paddingHorizontal: 16, alignItems: 'center', justifyContent: 'center', marginTop: 4 },
  actionText: { color: '#fff', fontSize: 13, fontWeight: '800' },
  actionSecondary: { backgroundColor: '#fff', borderWidth: 1, borderColor: '#dfe7e1', marginTop: 0 },
  actionSecondaryText: { color: GREEN },
  actionDanger: { backgroundColor: '#a33e35' },
  deleteCard: { backgroundColor: '#fffafa', borderColor: '#eed6d3', borderWidth: 1, borderRadius: 18, padding: 17, gap: 9, marginTop: 10 },
  deleteTitle: { color: '#873a33', fontSize: 18, fontWeight: '800' },
  actionCompact: { minHeight: 36, paddingHorizontal: 11, borderRadius: 11, marginTop: 0 },
  actionCompactText: { fontSize: 11 },
  actionDisabled: { opacity: 0.55 },
  devCode: { backgroundColor: '#fff7e8', borderColor: '#f0dfbf', borderWidth: 1, borderRadius: 12, padding: 13, alignItems: 'center', marginTop: 5 },
  devCodeLabel: { color: '#89651f', fontSize: 9, letterSpacing: 1.1, fontWeight: '800' },
  devCodeValue: { color: INK, fontSize: 28, letterSpacing: 5, fontWeight: '800', marginTop: 3 },
  devCodeHint: { color: '#806b46', fontSize: 10, marginTop: 4 },
  textButton: { alignSelf: 'center', padding: 8 },
  textButtonLabel: { color: GREEN, fontSize: 12, fontWeight: '700' },
  vehicleRow: { flexDirection: 'row', alignItems: 'center', borderTopWidth: 1, borderTopColor: '#edf1ee', paddingVertical: 11, gap: 8 },
  vehicleCopy: { flex: 1 },
  vehicleName: { color: INK, fontSize: 13, fontWeight: '800' },
  garageEmpty: { alignItems: 'center', paddingVertical: 18, paddingHorizontal: 12, borderTopWidth: 1, borderTopColor: '#edf1ee' },
  garageEmptyMark: { width: 38, height: 38, borderRadius: 13, backgroundColor: '#edf5ef', alignItems: 'center', justifyContent: 'center', marginBottom: 8 },
  garageEmptyGlyph: { color: GREEN, fontSize: 19, fontWeight: '800' },
  garageEmptyTitle: { color: INK, fontSize: 13, fontWeight: '800', textAlign: 'center' },
  removeButton: { paddingHorizontal: 7, paddingVertical: 8 },
  removeText: { color: '#8b514a', fontSize: 11, fontWeight: '700' },
  emptyCopy: { color: MUTED, fontSize: 12, borderTopWidth: 1, borderTopColor: '#edf1ee', paddingTop: 12 },
  picker: { borderTopWidth: 1, borderTopColor: '#edf1ee', paddingTop: 12, gap: 2 },
  pickerTitle: { color: INK, fontSize: 13, fontWeight: '800', textTransform: 'capitalize' },
  choice: { minHeight: 42, flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingHorizontal: 8, borderBottomWidth: 1, borderBottomColor: '#f0f3f1' },
  choiceText: { color: INK, fontSize: 12, fontWeight: '600', flex: 1 },
  choiceArrow: { color: GREEN, fontSize: 20, marginLeft: 8 },
  inlineSpinner: { marginVertical: 8 },
  loading: { minHeight: 160, justifyContent: 'center', alignItems: 'center', gap: 10 },
  errorBox: { backgroundColor: '#fff0ee', borderWidth: 1, borderColor: '#f0d0cc', borderRadius: 12, padding: 12 },
  errorText: { color: '#873a33', fontSize: 12, lineHeight: 17 },
  successBox: { backgroundColor: '#edf8f1', borderWidth: 1, borderColor: '#cce5d4', borderRadius: 12, padding: 12 },
  successText: { color: GREEN, fontSize: 12, lineHeight: 17 },
  footer: { paddingHorizontal: 4, paddingVertical: 8 },
  footerText: { color: MUTED, textAlign: 'center', fontSize: 10, lineHeight: 15 },
});
