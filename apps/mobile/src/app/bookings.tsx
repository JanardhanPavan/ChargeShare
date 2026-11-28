import { useCallback, useRef, useState } from 'react';
import { ActivityIndicator, Linking, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { router, useFocusEffect } from 'expo-router';
import { SafeAreaView } from 'react-native-safe-area-context';
import { ApiError, api, mockPaymentsEnabled, type Booking } from '../services/api';
import { readSessionToken } from '../services/session';
import PrimaryTabBar from '../components/PrimaryTabBar';
import { useThemeStyles } from '../preferences/Appearance';

const GREEN = '#176b4d';
const INK = '#15251f';
const MUTED = '#68766f';

export default function BookingsScreen() {
  const styles = useThemeStyles(baseStyles);
  const [items, setItems] = useState<Booking[]>([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [message, setMessage] = useState('');
  const [token, setToken] = useState<string | null>(null);
  const [reviewDrafts, setReviewDrafts] = useState<Record<string, { rating: number; comment: string }>>({});
  const activeTokenRef = useRef<string | null>(null);

  const refresh = useCallback(async (isActive: () => boolean = () => true) => {
    const currentToken = await readSessionToken();
    if (!isActive()) return;
    if (activeTokenRef.current !== currentToken) {
      activeTokenRef.current = currentToken;
      setItems([]);
      setReviewDrafts({});
      setMessage('');
      setBusyId(null);
      setLoading(true);
    }
    setToken(currentToken);
    if (!currentToken) { setItems([]); setLoading(false); return; }
    try {
      const nextItems = await api.getBookings(currentToken);
      if (isActive() && activeTokenRef.current === currentToken) { setItems(nextItems); setMessage(''); }
    }
    catch (error) { if (isActive() && activeTokenRef.current === currentToken) setMessage(error instanceof ApiError ? error.message : 'Could not load booking requests.'); }
    finally { if (isActive() && activeTokenRef.current === currentToken) setLoading(false); }
  }, []);

  useFocusEffect(useCallback(() => {
    let active = true;
    void refresh(() => active);
    return () => { active = false; };
  }, [refresh]));

  async function cancel(bookingId: string) {
    if (!token) return;
    setBusyId(bookingId);
    try {
      await api.cancelBooking(token, bookingId);
      if (activeTokenRef.current !== token) return;
      await refresh();
      if (activeTokenRef.current !== token) return;
      setMessage('Booking request cancelled.');
    } catch (error) { if (activeTokenRef.current === token) setMessage(error instanceof ApiError ? error.message : 'Could not cancel this request.'); }
    finally { if (activeTokenRef.current === token) setBusyId(null); }
  }

  async function completeMockPayment(booking: Booking) {
    if (!token || !mockPaymentsEnabled) return;
    setBusyId(booking.id);
    setMessage('');
    try {
      const attempt = await api.initiateMockPayment(token, booking.id, `mock-pay-${booking.id}`);
      if (attempt.status !== 'CAPTURED') await api.simulateMockPaymentSuccess(token, attempt.id);
      const result = await api.getPaymentStatus(token, attempt.id);
      if (activeTokenRef.current !== token) return;
      await refresh();
      if (activeTokenRef.current !== token) return;
      setMessage(result.bookingStatus === 'CONFIRMED'
        ? 'Booking confirmed by the signed mock provider callback. No real money was moved.'
        : `Mock payment status: ${result.status}. No real money was moved.`);
    } catch (error) { if (activeTokenRef.current === token) setMessage(error instanceof ApiError ? error.message : 'Mock checkout could not be completed.'); }
    finally { if (activeTokenRef.current === token) setBusyId(null); }
  }

  async function confirmSession(booking: Booking, action: 'ARRIVE' | 'START' | 'COMPLETE') {
    if (!token) return;
    setBusyId(booking.id);
    setMessage('');
    try {
      await api.confirmBookingSession(token, booking.id, action);
      if (activeTokenRef.current !== token) return;
      await refresh();
      if (activeTokenRef.current !== token) return;
      setMessage(action === 'ARRIVE' ? 'Your arrival is recorded. The owner must also confirm arrival.'
        : action === 'START' ? 'Session start recorded.' : 'Completion recorded. The owner must also confirm completion.');
    } catch (error) { if (activeTokenRef.current === token) setMessage(error instanceof ApiError ? error.message : 'Could not update the charging session.'); }
    finally { if (activeTokenRef.current === token) setBusyId(null); }
  }

  async function submitReview(booking: Booking) {
    if (!token) return;
    const draft = reviewDrafts[booking.id] ?? { rating: 5, comment: '' };
    setBusyId(booking.id);
    setMessage('');
    try {
      await api.reviewBooking(token, booking.id, draft.rating, draft.comment);
      if (activeTokenRef.current !== token) return;
      await refresh();
      if (activeTokenRef.current !== token) return;
      setMessage('Thanks. Your review has been submitted.');
    } catch (error) { if (activeTokenRef.current === token) setMessage(error instanceof ApiError ? error.message : 'Could not submit your review.'); }
    finally { if (activeTokenRef.current === token) setBusyId(null); }
  }

  async function openDirections(address: string) {
    const url = `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(address)}&travelmode=driving`;
    try { await Linking.openURL(url); }
    catch { setMessage('Could not open a maps app or browser for directions. You can still copy the private charger address.'); }
  }

  return <SafeAreaView style={styles.safe}>
    <ScrollView contentContainerStyle={styles.page}>
      <Pressable accessibilityRole="button" onPress={() => router.push('/')}><Text style={styles.back}>‹ Explore chargers</Text></Pressable>
      <View style={styles.headingRow}>
        <View style={styles.headingCopy}>
          <Text style={styles.eyebrow}>YOUR CHARGING ACTIVITY</Text>
          <Text style={styles.title}>Bookings</Text>
        </View>
        {!!items.length && <View style={styles.countPill}><Text style={styles.countText}>{items.length}</Text></View>}
      </View>
      <Text style={styles.caption}>Follow each request from owner review through payment and your charging session.</Text>
      <View style={styles.flowCard}>
        <Text style={styles.flowTitle}>How a booking works</Text>
        <View style={styles.flowSteps}>
          <FlowStep number="1" label="Request" />
          <View style={styles.flowLine} />
          <FlowStep number="2" label="Owner approves" />
          <View style={styles.flowLine} />
          <FlowStep number="3" label="Pay to confirm" />
        </View>
        <Text style={styles.flowNote}>A request is not confirmed, and no payment is due, until the owner accepts.</Text>
      </View>
      {loading ? <ActivityIndicator color={GREEN} style={{ marginTop: 24 }} /> : !token ? (
        <View style={styles.empty}>
          <View style={styles.emptyMark}><Text style={styles.emptyGlyph}>▤</Text></View>
          <Text style={styles.cardTitle}>Your bookings live here</Text>
          <Text style={styles.body}>Sign in to see requests, owner decisions, and session updates.</Text>
          <Pressable accessibilityRole="button" onPress={() => router.push('/account')} style={styles.emptyAction}><Text style={styles.emptyActionText}>Sign in</Text></Pressable>
        </View>
      ) : !items.length ? (
        <View style={styles.empty}>
          <View style={styles.emptyMark}><Text style={styles.emptyGlyph}>⌖</Text></View>
          <Text style={styles.cardTitle}>No requests yet</Text>
          <Text style={styles.body}>When you request a compatible charger, you’ll see its owner decision and next steps here.</Text>
          <Pressable accessibilityRole="button" onPress={() => router.push('/')} style={styles.emptyAction}><Text style={styles.emptyActionText}>Explore chargers</Text></Pressable>
        </View>
      ) : items.map((item) => {
        const canCancel = ['PENDING_OWNER', 'AWAITING_PAYMENT'].includes(item.status);
        return <View key={item.id} style={styles.card}>
          <View style={styles.cardHead}>
            <View style={styles.bookingTitleBlock}>
              <Text style={styles.cardTitle}>{item.listingTitle}</Text>
              <Text style={styles.reference}>Ref {item.reference}</Text>
            </View>
            <Text style={[styles.badge, statusBadgeStyle(item.status, styles)]}>{item.status.replaceAll('_', ' ')}</Text>
          </View>
          <Text style={styles.statusSummary}>{bookingStatusMessage(item.status)}</Text>
          <View style={styles.bookingTime}>
            <Text style={styles.timeLabel}>CHARGING WINDOW</Text>
            <Text style={styles.body}>{new Date(item.startAt).toLocaleString()} – {new Date(item.endAt).toLocaleString()}</Text>
          </View>
          <Text style={styles.price}>₹{(item.quotedTotalPaise / 100).toFixed(2)} {item.status === 'CONFIRMED' ? 'simulated · no money moved' : 'estimated · no payment taken'}</Text>
          {item.accessAddress && <View style={styles.address}>
            <Text style={styles.addressTitle}>Private charger address</Text>
            <Text selectable style={styles.body}>{item.accessAddress}</Text>
            <Pressable accessibilityRole="button" accessibilityLabel="Open directions to the private charger" onPress={() => void openDirections(item.accessAddress!)} style={styles.directions}>
              <Text style={styles.directionsText}>Open directions</Text>
            </Pressable>
          </View>}
          {item.status === 'AWAITING_PAYMENT' && mockPaymentsEnabled && <View style={styles.mockPanel}>
            <Text style={styles.mockTitle}>Development checkout</Text>
            <Text style={styles.body}>Simulation only. It will confirm this booking without moving real money.</Text>
            <Pressable accessibilityRole="button" disabled={busyId !== null} onPress={() => void completeMockPayment(item)} style={[styles.pay, busyId !== null && { opacity: 0.55 }]}>
              <Text style={styles.payText}>{busyId === item.id ? 'Simulating…' : 'Complete mock checkout · no charge'}</Text>
            </Pressable>
          </View>}
          {item.status === 'AWAITING_PAYMENT' && !mockPaymentsEnabled && <View style={styles.mockPanel}>
            <Text style={styles.mockTitle}>Payment unavailable</Text>
            <Text style={styles.body}>The owner accepted this request, but payment checkout is not configured for this build. The booking is not confirmed and no payment was taken.</Text>
          </View>}
          {item.status === 'CONFIRMED' && !item.driverArrived && <Pressable accessibilityRole="button" disabled={busyId !== null} onPress={() => void confirmSession(item, 'ARRIVE')} style={styles.sessionAction}><Text style={styles.sessionActionText}>{busyId === item.id ? 'Saving…' : 'Confirm my arrival'}</Text></Pressable>}
          {item.status === 'CONFIRMED' && item.driverArrived && <Text style={styles.body}>Arrival recorded · waiting for owner</Text>}
          {item.status === 'ARRIVED' && <Pressable accessibilityRole="button" disabled={busyId !== null} onPress={() => void confirmSession(item, 'START')} style={styles.sessionAction}><Text style={styles.sessionActionText}>{busyId === item.id ? 'Saving…' : 'Confirm session start'}</Text></Pressable>}
          {item.status === 'IN_PROGRESS' && !item.driverCompleted && <Pressable accessibilityRole="button" disabled={busyId !== null} onPress={() => void confirmSession(item, 'COMPLETE')} style={styles.sessionAction}><Text style={styles.sessionActionText}>{busyId === item.id ? 'Saving…' : 'Confirm session completion'}</Text></Pressable>}
          {item.status === 'IN_PROGRESS' && item.driverCompleted && <Text style={styles.body}>Your completion is recorded · waiting for owner</Text>}
          {item.status === 'COMPLETED' && !item.driverReviewSubmitted && <View style={styles.reviewPanel}>
            <Text style={styles.mockTitle}>Rate this charger</Text>
            <View accessibilityRole="radiogroup" accessibilityLabel="Rate this charger from one to five stars" style={styles.ratingRow}>{[1, 2, 3, 4, 5].map((rating) => <Pressable key={rating} accessibilityRole="radio" accessibilityLabel={`${rating} star${rating === 1 ? '' : 's'}`} accessibilityState={{ checked: (reviewDrafts[item.id]?.rating ?? 5) === rating }} onPress={() => setReviewDrafts((current) => ({ ...current, [item.id]: { ...(current[item.id] ?? { rating: 5, comment: '' }), rating } }))}><Text style={[styles.star, (reviewDrafts[item.id]?.rating ?? 5) >= rating && styles.starSelected]}>★</Text></Pressable>)}</View>
            <TextInput accessibilityLabel="Review comment" value={reviewDrafts[item.id]?.comment ?? ''} onChangeText={(comment) => setReviewDrafts((current) => ({ ...current, [item.id]: { ...(current[item.id] ?? { rating: 5, comment: '' }), comment } }))} placeholder="Optional comment" maxLength={1000} multiline style={styles.reviewInput} />
            <Pressable accessibilityRole="button" disabled={busyId !== null} onPress={() => void submitReview(item)} style={styles.pay}><Text style={styles.payText}>{busyId === item.id ? 'Submitting…' : 'Submit review'}</Text></Pressable>
          </View>}
          {item.status === 'COMPLETED' && item.driverReviewSubmitted && <Text style={styles.body}>Review submitted · thank you</Text>}
          <Pressable accessibilityRole="button" onPress={() => router.push({ pathname: '/support', params: { bookingId: item.id } })} style={styles.helpLink}>
            <Text style={styles.helpLinkText}>Get help with this booking</Text>
          </Pressable>
          {canCancel && <Pressable accessibilityRole="button" disabled={busyId !== null} onPress={() => void cancel(item.id)} style={styles.cancel}>
            <Text style={styles.cancelText}>{busyId === item.id ? 'Cancelling…' : 'Cancel request'}</Text>
          </Pressable>}
        </View>;
      })}
      {!!message && <Text accessibilityRole="alert" style={styles.message}>{message}</Text>}
    </ScrollView>
    <PrimaryTabBar active="bookings" />
  </SafeAreaView>;
}

const baseStyles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: '#f8faf8' },
  page: { padding: 20, paddingBottom: 32, maxWidth: 680, width: '100%', alignSelf: 'center' },
  back: { color: GREEN, fontSize: 12, fontWeight: '800', paddingVertical: 7, marginBottom: 13 },
  headingRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  headingCopy: { flex: 1 },
  eyebrow: { color: GREEN, fontSize: 9, letterSpacing: 1.5, fontWeight: '800', marginBottom: 4 },
  title: { color: INK, fontSize: 28, fontWeight: '800', letterSpacing: -0.5 },
  countPill: { width: 34, height: 34, borderRadius: 12, backgroundColor: '#edf5ef', alignItems: 'center', justifyContent: 'center' },
  countText: { color: GREEN, fontSize: 13, fontWeight: '800' },
  caption: { color: MUTED, fontSize: 12, lineHeight: 18, marginTop: 6, marginBottom: 15 },
  flowCard: { backgroundColor: '#173f31', borderRadius: 17, padding: 14, marginBottom: 17 },
  flowTitle: { color: '#fff', fontSize: 12, fontWeight: '800' },
  flowSteps: { flexDirection: 'row', alignItems: 'center', marginTop: 13 },
  flowLine: { flex: 1, height: 1, backgroundColor: '#527362', marginHorizontal: 5, marginBottom: 13 },
  flowNote: { color: '#d7e6dc', fontSize: 10, lineHeight: 15, marginTop: 11 },
  flowStep: { minWidth: 68, alignItems: 'center', gap: 4 },
  flowNumber: { color: '#c8e6d1', fontSize: 9, fontWeight: '800' },
  flowLabel: { color: '#fff', fontSize: 9, fontWeight: '700', textAlign: 'center' },
  card: { backgroundColor: '#fff', borderRadius: 15, borderWidth: 1, borderColor: '#e2eae4', padding: 15, marginBottom: 12 },
  cardHead: { flexDirection: 'row', justifyContent: 'space-between', gap: 10, alignItems: 'center' },
  bookingTitleBlock: { flex: 1 },
  cardTitle: { color: INK, fontSize: 14, fontWeight: '800', flexShrink: 1 },
  reference: { color: MUTED, fontSize: 10, marginTop: 4 },
  badge: { color: GREEN, backgroundColor: '#edf5ef', borderRadius: 10, paddingHorizontal: 8, paddingVertical: 5, fontSize: 10, fontWeight: '800' },
  badgeWaiting: { color: '#85611f', backgroundColor: '#fff5e2' },
  badgeFinished: { color: '#5e6c64', backgroundColor: '#f0f3f1' },
  statusSummary: { color: '#425249', fontSize: 11, lineHeight: 16, marginTop: 11, backgroundColor: '#f5f8f5', borderRadius: 10, padding: 9 },
  bookingTime: { marginTop: 12, paddingTop: 10, borderTopWidth: 1, borderTopColor: '#edf1ee' },
  timeLabel: { color: MUTED, fontSize: 8, fontWeight: '800', letterSpacing: 1 },
  body: { color: MUTED, fontSize: 12, lineHeight: 18, marginTop: 8 },
  price: { color: INK, fontSize: 12, fontWeight: '700', marginTop: 10 },
  cancel: { alignSelf: 'flex-start', paddingVertical: 10, marginTop: 6 },
  cancelText: { color: '#a43b35', fontSize: 12, fontWeight: '800' },
  sessionAction: { alignSelf: 'flex-start', paddingHorizontal: 12, paddingVertical: 9, marginTop: 8, backgroundColor: '#e8f4ec', borderRadius: 9 },
  sessionActionText: { color: GREEN, fontSize: 12, fontWeight: '800' },
  helpLink: { alignSelf: 'flex-start', paddingVertical: 9, marginTop: 5 },
  helpLinkText: { color: GREEN, fontSize: 12, fontWeight: '800' },
  reviewPanel: { backgroundColor: '#fff7e8', borderWidth: 1, borderColor: '#f1dfb9', borderRadius: 12, padding: 12, marginTop: 14 },
  ratingRow: { flexDirection: 'row', marginTop: 5 },
  star: { color: '#c7cfc9', fontSize: 26, paddingRight: 4 },
  starSelected: { color: '#d39318' },
  reviewInput: { borderWidth: 1, borderColor: '#dfe7e1', borderRadius: 9, padding: 9, marginTop: 9, minHeight: 54, color: INK, backgroundColor: '#fff', textAlignVertical: 'top' },
  address: { backgroundColor: '#edf5ef', borderRadius: 10, padding: 11, marginTop: 12 },
  addressTitle: { color: GREEN, fontWeight: '800', fontSize: 11 },
  directions: { alignSelf: 'flex-start', paddingVertical: 9, paddingHorizontal: 11, marginTop: 9, borderRadius: 8, backgroundColor: GREEN },
  directionsText: { color: '#fff', fontSize: 11, fontWeight: '800' },
  mockPanel: { backgroundColor: '#fff7e8', borderWidth: 1, borderColor: '#f1dfb9', borderRadius: 12, padding: 12, marginTop: 14 },
  mockTitle: { color: '#76541d', fontSize: 12, fontWeight: '800' },
  pay: { backgroundColor: GREEN, borderRadius: 10, paddingHorizontal: 12, paddingVertical: 11, alignItems: 'center', marginTop: 10 },
  payText: { color: '#fff', fontSize: 11, fontWeight: '800' },
  empty: { alignItems: 'center', backgroundColor: '#fff', borderRadius: 17, padding: 22, marginTop: 3, borderWidth: 1, borderColor: '#e2eae4' },
  emptyMark: { width: 42, height: 42, borderRadius: 14, backgroundColor: '#edf5ef', alignItems: 'center', justifyContent: 'center', marginBottom: 10 },
  emptyGlyph: { color: GREEN, fontSize: 20 },
  emptyAction: { backgroundColor: GREEN, paddingVertical: 10, paddingHorizontal: 15, borderRadius: 10, marginTop: 13, minWidth: 130, alignItems: 'center' },
  emptyActionText: { color: '#fff', fontWeight: '800', fontSize: 11 },
  message: { color: '#8c4b17', backgroundColor: '#fff7e8', padding: 11, borderRadius: 10, marginTop: 12, fontSize: 12 },
});

function FlowStep({ number, label }: { number: string; label: string }) {
  const styles = useThemeStyles(baseStyles);
  return <View style={styles.flowStep}><Text style={styles.flowNumber}>{number}</Text><Text style={styles.flowLabel}>{label}</Text></View>;
}

function bookingStatusMessage(status: string): string {
  switch (status) {
    case 'PENDING_OWNER': return 'Waiting for the owner to review. No payment has been taken.';
    case 'AWAITING_PAYMENT': return mockPaymentsEnabled
      ? 'The owner accepted. Complete the development checkout to confirm this booking.'
      : 'The owner accepted. Payment checkout is not configured, so the booking is not confirmed.';
    case 'CONFIRMED': return 'Payment was captured and the booking is confirmed. Confirm your arrival with the owner.';
    case 'ARRIVED': return 'Both participants confirmed arrival. Confirm when the charging session starts.';
    case 'IN_PROGRESS': return 'Charging session in progress. Both participants must confirm completion.';
    case 'COMPLETED': return 'Session completed. Share a rating to help other drivers.';
    case 'REJECTED': return 'The owner declined this request. No payment was taken.';
    case 'CANCELLED': return 'This request was cancelled. No payment was taken.';
    case 'EXPIRED': return 'The request window expired before it was confirmed.';
    default: return 'Check the booking history for the latest update.';
  }
}

function statusBadgeStyle(status: string, styles: typeof baseStyles) {
  if (['PENDING_OWNER', 'AWAITING_PAYMENT'].includes(status)) return styles.badgeWaiting;
  if (['REJECTED', 'CANCELLED', 'EXPIRED', 'COMPLETED'].includes(status)) return styles.badgeFinished;
  return undefined;
}
