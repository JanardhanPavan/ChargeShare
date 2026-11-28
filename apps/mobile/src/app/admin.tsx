import { useCallback, useState } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { router, useFocusEffect } from 'expo-router';
import { SafeAreaView } from 'react-native-safe-area-context';

import { ApiError, api, type ListingReviewItem } from '@/services/api';
import { readSessionToken } from '@/services/session';
import { useThemeStyles } from '../preferences/Appearance';

const GREEN = '#176b4d';
const INK = '#15251f';
const MUTED = '#68766f';

export default function AdminScreen() {
  const styles = useThemeStyles(baseStyles);
  const [token, setToken] = useState<string | null>(null);
  const [items, setItems] = useState<ListingReviewItem[]>([]);
  const [notes, setNotes] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const load = useCallback(async (activeToken: string) => {
    setBusy(true);
    setError('');
    try {
      setItems(await api.getListingReviewQueue(activeToken));
    } catch (cause) {
      setError(cause instanceof ApiError && cause.status === 403
        ? 'Administrator access is required to review charger listings.'
        : cause instanceof Error ? cause.message : 'Could not load the review queue.');
    } finally {
      setBusy(false);
    }
  }, []);

  useFocusEffect(useCallback(() => {
    let mounted = true;
    void readSessionToken().then((savedToken) => {
      if (!mounted) return;
      setToken(savedToken);
      if (savedToken) void load(savedToken);
      else setError('Sign in with an administrator account to access this queue.');
    });
    return () => { mounted = false; };
  }, [load]));

  async function decide(item: ListingReviewItem, decision: 'APPROVE' | 'REJECT') {
    if (!token) return;
    const note = notes[item.id]?.trim() ?? '';
    if (note.length < 20) {
      setError('Add a review note of at least 20 characters before recording a decision.');
      return;
    }
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await api.reviewListing(token, item.id, decision, note);
      setItems((current) => current.filter((pending) => pending.id !== item.id));
      setMessage(decision === 'APPROVE'
        ? 'Listing approved and kept paused until the owner adds availability and activates it.'
        : 'Listing rejected. The decision and review note were recorded.');
      setNotes((current) => { const next = { ...current }; delete next[item.id]; return next; });
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not record this review.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <SafeAreaView style={styles.safe}>
      <ScrollView contentContainerStyle={styles.page} keyboardShouldPersistTaps="handled">
        <Pressable accessibilityRole="button" onPress={() => router.back()}><Text style={styles.back}>‹  Back</Text></Pressable>
        <Text style={styles.eyebrow}>CHARGESHARE STAFF</Text>
        <Text style={styles.heading}>Charger review queue</Text>
        <Text style={styles.intro}>Review the owner’s charger description and safety attestations. Exact address and exact coordinates are hidden here. Approval records an auditable decision and keeps the listing paused.</Text>
        {!!message && <Text accessibilityRole="alert" style={styles.success}>{message}</Text>}
        {token && !!error && <Text accessibilityRole="alert" style={styles.error}>{error}</Text>}
        {busy && <ActivityIndicator color={GREEN} />}
        {!busy && !token && <View style={styles.gateCard}>
          <Text style={styles.gateTitle}>Staff sign-in required</Text>
          <Text style={styles.gateBody}>Use an administrator account to access listing reviews. Standard accounts cannot approve or reject charger listings.</Text>
          <Pressable accessibilityRole="button" onPress={() => router.push('/account')} style={styles.gateButton}><Text style={styles.gateButtonText}>Go to account</Text></Pressable>
        </View>}
        {token && !busy && !error && items.length === 0 && <Text style={styles.empty}>No pending listings.</Text>}
        {items.map((item) => (
          <View key={item.id} style={styles.card}>
            <Text style={styles.title}>{item.title}</Text>
            <Text style={styles.meta}>Submitted {new Date(item.createdAt).toLocaleString()}</Text>
            <Text style={styles.label}>Owner account</Text><Text selectable style={styles.value}>{item.ownerUserId}</Text>
            <Text style={styles.label}>Charger identification</Text>
            <Text style={styles.value}>{item.chargerModelId
              ? [item.manufacturerName, item.chargerModelName, item.hardwareRevision].filter(Boolean).join(' · ') || 'Catalogue charger'
              : item.manualChargerDescription || 'No charger description'}</Text>
            <Text style={styles.label}>Owner attestations</Text>
            <Text style={styles.value}>{item.physicalChargerConfirmed ? 'Physical charger confirmed' : 'Physical charger not confirmed'}</Text>
            <Text style={styles.value}>{item.safetyRequirementsAcknowledged ? 'Safety requirements acknowledged' : 'Safety acknowledgement missing'}</Text>
            <Text style={styles.label}>Approximate area and asking price</Text>
            <Text style={styles.value}>{item.approximateLatitude.toFixed(2)}, {item.approximateLongitude.toFixed(2)} · ₹{(item.pricePerHourPaise / 100).toFixed(2)} per hour</Text>
            <Text style={styles.label}>Review note</Text>
            <TextInput accessibilityLabel={`Review note for ${item.title}`} multiline maxLength={2000} value={notes[item.id] ?? ''}
              onChangeText={(value) => setNotes((current) => ({ ...current, [item.id]: value }))}
              style={styles.input} placeholder="Describe what was checked and why this decision is appropriate." />
            <View style={styles.buttons}>
              <Pressable accessibilityRole="button" disabled={busy} onPress={() => void decide(item, 'APPROVE')} style={[styles.button, styles.approve, busy && styles.disabled]}><Text style={styles.buttonText}>Approve</Text></Pressable>
              <Pressable accessibilityRole="button" disabled={busy} onPress={() => void decide(item, 'REJECT')} style={[styles.button, styles.reject, busy && styles.disabled]}><Text style={styles.buttonText}>Reject</Text></Pressable>
            </View>
          </View>
        ))}
      </ScrollView>
    </SafeAreaView>
  );
}

const baseStyles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: '#f8faf8' }, page: { padding: 20, paddingBottom: 40, width: '100%', maxWidth: 760, alignSelf: 'center', gap: 12 },
  back: { color: GREEN, fontSize: 14, fontWeight: '700' }, eyebrow: { color: GREEN, fontSize: 10, letterSpacing: 1.6, fontWeight: '800', marginTop: 6 },
  heading: { color: INK, fontSize: 27, fontWeight: '800' }, intro: { color: MUTED, fontSize: 13, lineHeight: 20 }, card: { backgroundColor: '#fff', borderWidth: 1, borderColor: '#e3eae5', borderRadius: 16, padding: 16, gap: 7, marginTop: 6 },
  title: { color: INK, fontSize: 17, fontWeight: '800' }, meta: { color: MUTED, fontSize: 11 }, label: { color: INK, fontSize: 11, fontWeight: '800', marginTop: 5 }, value: { color: '#43534b', fontSize: 12, lineHeight: 18 },
  input: { minHeight: 88, borderWidth: 1, borderColor: '#dfe7e1', borderRadius: 11, padding: 10, color: INK, textAlignVertical: 'top' }, buttons: { flexDirection: 'row', gap: 10 }, button: { flex: 1, minHeight: 42, alignItems: 'center', justifyContent: 'center', borderRadius: 10 }, approve: { backgroundColor: GREEN }, reject: { backgroundColor: '#a33e35' }, buttonText: { color: '#fff', fontWeight: '800', fontSize: 13 }, disabled: { opacity: 0.55 },
  empty: { color: MUTED, paddingVertical: 20 }, gateCard: { backgroundColor: '#fff', borderWidth: 1, borderColor: '#e3eae5', borderRadius: 15, padding: 16, gap: 9, marginTop: 6 }, gateTitle: { color: INK, fontSize: 15, fontWeight: '800' }, gateBody: { color: MUTED, fontSize: 12, lineHeight: 18 }, gateButton: { backgroundColor: GREEN, borderRadius: 10, paddingVertical: 12, alignItems: 'center', marginTop: 4 }, gateButtonText: { color: '#fff', fontSize: 12, fontWeight: '800' }, error: { color: '#873a33', backgroundColor: '#fff0ee', padding: 12, borderRadius: 10 }, success: { color: GREEN, backgroundColor: '#edf8f1', padding: 12, borderRadius: 10 },
});
