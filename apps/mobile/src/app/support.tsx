import { useCallback, useRef, useState } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { router, useFocusEffect, useLocalSearchParams } from 'expo-router';
import { SafeAreaView } from 'react-native-safe-area-context';
import { ApiError, api, type SupportTicketDetail, type SupportTicketSummary } from '../services/api';
import { readSessionToken } from '../services/session';
import { useThemeStyles } from '../preferences/Appearance';

const GREEN = '#176b4d';
const INK = '#15251f';
const MUTED = '#68766f';
const CATEGORIES = ['BOOKING', 'CHARGER_ACCESS', 'SAFETY', 'PAYMENT', 'OTHER'] as const;

export default function SupportScreen() {
  const styles = useThemeStyles(baseStyles);
  const params = useLocalSearchParams<{ bookingId?: string | string[] }>();
  const bookingId = Array.isArray(params.bookingId) ? params.bookingId[0] : params.bookingId;
  const [token, setToken] = useState<string | null>(null);
  const [tickets, setTickets] = useState<SupportTicketSummary[]>([]);
  const [selected, setSelected] = useState<SupportTicketDetail | null>(null);
  const [category, setCategory] = useState<(typeof CATEGORIES)[number]>('BOOKING');
  const [subject, setSubject] = useState('');
  const [firstMessage, setFirstMessage] = useState('');
  const [reply, setReply] = useState('');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const activeTokenRef = useRef<string | null>(null);

  const refresh = useCallback(async (activeToken: string) => {
    const nextTickets = await api.getSupportTickets(activeToken);
    if (activeTokenRef.current === activeToken) setTickets(nextTickets);
  }, []);

  useFocusEffect(useCallback(() => {
    let mounted = true;
    void readSessionToken().then(async (savedToken) => {
      if (!mounted) return;
      if (activeTokenRef.current !== savedToken) {
        activeTokenRef.current = savedToken;
        setTickets([]);
        setSelected(null);
        setCategory('BOOKING');
        setSubject('');
        setFirstMessage('');
        setReply('');
        setMessage('');
        setBusy(false);
        setLoading(Boolean(savedToken));
      }
      setToken(savedToken);
      if (!savedToken) { setLoading(false); return; }
      try { await refresh(savedToken); }
      catch (error) { if (mounted && activeTokenRef.current === savedToken) setMessage(error instanceof ApiError ? error.message : 'Could not load support tickets.'); }
      finally { if (mounted) setLoading(false); }
    });
    return () => { mounted = false; };
  }, [refresh]));

  async function openTicket(ticket: SupportTicketSummary) {
    if (!token) return;
    const requestToken = token;
    try {
      const detail = await api.getSupportTicket(requestToken, ticket.id);
      if (activeTokenRef.current === requestToken) { setSelected(detail); setMessage(''); }
    }
    catch (error) { if (activeTokenRef.current === requestToken) setMessage(error instanceof ApiError ? error.message : 'Could not open this support ticket.'); }
  }

  async function createTicket() {
    if (!token) { router.push('/account'); return; }
    if (!subject.trim() || !firstMessage.trim()) { setMessage('Enter a subject and describe what happened.'); return; }
    setBusy(true);
    setMessage('');
    try {
      const created = await api.createSupportTicket(token, { ...(bookingId ? { bookingId } : {}), category, subject: subject.trim(), message: firstMessage.trim() });
      if (activeTokenRef.current !== token) return;
      setSelected(created);
      setSubject('');
      setFirstMessage('');
      await refresh(token);
      if (activeTokenRef.current === token) setMessage('Support request opened. You can reply here to add information.');
    } catch (error) { if (activeTokenRef.current === token) setMessage(error instanceof ApiError ? error.message : 'Could not open a support request.'); }
    finally { if (activeTokenRef.current === token) setBusy(false); }
  }

  async function sendReply() {
    if (!token || !selected || !reply.trim()) return;
    setBusy(true);
    setMessage('');
    try {
      const requestToken = token;
      const updated = await api.replyToSupportTicket(requestToken, selected.ticket.id, reply.trim());
      if (activeTokenRef.current !== requestToken) return;
      setSelected(updated);
      setReply('');
      await refresh(token);
    } catch (error) { if (activeTokenRef.current === token) setMessage(error instanceof ApiError ? error.message : 'Could not send your reply.'); }
    finally { if (activeTokenRef.current === token) setBusy(false); }
  }

  return <SafeAreaView style={styles.safe}><ScrollView contentContainerStyle={styles.page} keyboardShouldPersistTaps="handled">
    <Pressable accessibilityRole="button" onPress={() => router.back()}><Text style={styles.back}>‹ Back</Text></Pressable>
    <Text style={styles.eyebrow}>CHARGESHARE HELP</Text>
    <Text style={styles.heading}>Support</Text>
    <Text style={styles.caption}>Tell us what happened. Safety concerns are routed to the support queue; emergencies should be handled through local emergency services.</Text>
    {loading ? <ActivityIndicator color={GREEN} /> : !token ? <View style={styles.card}>
      <Text style={styles.section}>Sign in to contact support</Text>
      <Text style={styles.body}>You can open a request, track replies, and add information from your account.</Text>
      <Action label="Go to account" onPress={() => router.push('/account')} />
    </View> : <>
      <View style={styles.card}>
        <Text style={styles.section}>Open a support request</Text>
        {bookingId && <Text style={styles.help}>Linked booking: {bookingId}</Text>}
        <Text style={styles.label}>Category</Text>
        <View style={styles.categories} accessibilityRole="radiogroup" accessibilityLabel="Choose support category">{CATEGORIES.map((item) => <Pressable key={item} accessibilityRole="radio" accessibilityLabel={item.replaceAll('_', ' ')} accessibilityState={{ checked: category === item }} onPress={() => setCategory(item)} style={[styles.category, category === item && styles.categorySelected]}><Text style={[styles.categoryText, category === item && styles.categoryTextSelected]}>{item.replaceAll('_', ' ')}</Text></Pressable>)}</View>
        <Field label="Subject" value={subject} onChangeText={setSubject} placeholder="Briefly summarize the issue" />
        <Field label="What happened?" value={firstMessage} onChangeText={setFirstMessage} placeholder="Share the details support needs" multiline />
        <Action label={busy ? 'Opening…' : 'Open support request'} onPress={() => void createTicket()} disabled={busy} />
      </View>
      <Text style={styles.section}>Your requests</Text>
      {!tickets.length ? <Text style={styles.help}>No support requests yet.</Text> : tickets.map((ticket) => <Pressable key={ticket.id} accessibilityRole="button" accessibilityLabel={`${ticket.subject}, ${ticket.status.replaceAll('_', ' ')}, ${ticket.category.replaceAll('_', ' ')}`} accessibilityState={{ selected: selected?.ticket.id === ticket.id }} onPress={() => void openTicket(ticket)} style={[styles.ticket, selected?.ticket.id === ticket.id && styles.ticketSelected]}><Text style={styles.ticketTitle}>{ticket.subject}</Text><Text style={styles.help}>{ticket.status.replaceAll('_', ' ')} · {ticket.category.replaceAll('_', ' ')}</Text></Pressable>)}
      {selected && <View style={styles.card}><Text style={styles.section}>{selected.ticket.subject}</Text><Text style={styles.help}>{selected.ticket.status.replaceAll('_', ' ')} · {selected.ticket.category.replaceAll('_', ' ')}</Text>
        {selected.messages.map((item) => <View key={item.id} style={[styles.messageBubble, item.authorRole === 'DRIVER' || item.authorRole === 'OWNER' ? styles.userBubble : styles.staffBubble]}><Text style={styles.messageRole}>{item.authorRole === 'ADMIN' || item.authorRole === 'SUPPORT' ? 'ChargeShare support' : 'You'}</Text><Text style={styles.body}>{item.message}</Text><Text style={styles.timestamp}>{new Date(item.createdAt).toLocaleString()}</Text></View>)}
        <Field label="Reply" value={reply} onChangeText={setReply} placeholder="Add more information" multiline />
        <Action label={busy ? 'Sending…' : 'Send reply'} onPress={() => void sendReply()} disabled={busy || !reply.trim()} />
        {selected.ticket.resolvedAt && <Text style={styles.help}>Sending a reply reopens this request for support.</Text>}
      </View>}
    </>}
    {!!message && <Text accessibilityRole="alert" style={styles.notice}>{message}</Text>}
  </ScrollView></SafeAreaView>;
}

function Field(props: { label: string; value: string; onChangeText: (value: string) => void; placeholder: string; multiline?: boolean }) {
  const styles = useThemeStyles(baseStyles);
  return <View style={styles.field}><Text style={styles.label}>{props.label}</Text><TextInput accessibilityLabel={props.label} value={props.value} onChangeText={props.onChangeText} placeholder={props.placeholder} multiline={props.multiline} maxLength={props.label === 'Subject' ? 160 : 5000} style={[styles.input, props.multiline && styles.multiline]} /></View>;
}
function Action(props: { label: string; onPress: () => void; disabled?: boolean }) {
  const styles = useThemeStyles(baseStyles);
  return <Pressable accessibilityRole="button" disabled={props.disabled} onPress={props.onPress} style={[styles.action, props.disabled && { opacity: 0.55 }]}><Text style={styles.actionText}>{props.label}</Text></Pressable>;
}

const baseStyles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: '#f8faf8' }, page: { padding: 22, paddingBottom: 48, maxWidth: 680, width: '100%', alignSelf: 'center' },
  back: { color: GREEN, fontWeight: '700', paddingVertical: 8 }, eyebrow: { color: GREEN, fontSize: 10, letterSpacing: 1.5, fontWeight: '800', marginTop: 7 }, heading: { color: INK, fontSize: 28, fontWeight: '800', marginTop: 4 },
  caption: { color: MUTED, fontSize: 13, lineHeight: 19, marginTop: 6, marginBottom: 18 }, card: { backgroundColor: '#fff', borderRadius: 15, borderWidth: 1, borderColor: '#e2eae4', padding: 15, marginBottom: 18 },
  section: { color: INK, fontSize: 17, fontWeight: '800', marginBottom: 10 }, body: { color: INK, fontSize: 13, lineHeight: 19 }, help: { color: MUTED, fontSize: 11, lineHeight: 16, marginBottom: 8 }, label: { color: INK, fontSize: 12, fontWeight: '700', marginBottom: 6 },
  field: { marginTop: 8, marginBottom: 8 }, input: { borderWidth: 1, borderColor: '#dfe7e1', borderRadius: 10, padding: 11, color: INK, backgroundColor: '#fff', fontSize: 13 }, multiline: { minHeight: 86, textAlignVertical: 'top' },
  categories: { flexDirection: 'row', flexWrap: 'wrap', gap: 7, marginBottom: 4 }, category: { borderWidth: 1, borderColor: '#dfe7e1', borderRadius: 20, paddingVertical: 7, paddingHorizontal: 10 }, categorySelected: { borderColor: GREEN, backgroundColor: '#edf5ef' }, categoryText: { color: MUTED, fontSize: 10, fontWeight: '700' }, categoryTextSelected: { color: GREEN },
  action: { backgroundColor: GREEN, borderRadius: 10, paddingVertical: 12, alignItems: 'center', marginTop: 8 }, actionText: { color: '#fff', fontSize: 12, fontWeight: '800' }, ticket: { backgroundColor: '#fff', borderWidth: 1, borderColor: '#e2eae4', borderRadius: 12, padding: 12, marginBottom: 8 }, ticketSelected: { borderColor: GREEN }, ticketTitle: { color: INK, fontSize: 13, fontWeight: '800', marginBottom: 5 },
  messageBubble: { borderRadius: 11, padding: 11, marginTop: 9 }, userBubble: { backgroundColor: '#edf5ef', alignSelf: 'flex-end', maxWidth: '92%' }, staffBubble: { backgroundColor: '#f1f3f1', alignSelf: 'flex-start', maxWidth: '92%' }, messageRole: { color: GREEN, fontSize: 10, fontWeight: '800', marginBottom: 5 }, timestamp: { color: MUTED, fontSize: 9, marginTop: 6 }, notice: { color: GREEN, backgroundColor: '#edf5ef', borderRadius: 9, padding: 11, marginTop: 8, fontSize: 12 },
});
