import { useCallback, useEffect, useRef, useState } from 'react';
import { ActivityIndicator, Platform, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { router, useFocusEffect } from 'expo-router';
import { SafeAreaView } from 'react-native-safe-area-context';
import { ApiError, api, type AvailabilityWindow, type Booking, type ChargerListing, type ChargerModel, type Manufacturer } from '../services/api';
import { readSessionToken, SESSION_CHANGE_EVENT } from '@/services/session';
import PrimaryTabBar from '../components/PrimaryTabBar';
import LocalDateTimeField from '../components/LocalDateTimeField';
import { useThemeStyles } from '../preferences/Appearance';

const GREEN = '#176b4d';
const INK = '#15251f';
const MUTED = '#68766f';

export default function OwnerScreen() {
  const styles = useThemeStyles(baseStyles);
  const [token, setToken] = useState<string | null>(null);
  const [listings, setListings] = useState<ChargerListing[]>([]);
  const [availability, setAvailability] = useState<Record<string, AvailabilityWindow[]>>({});
  const [ownerBookings, setOwnerBookings] = useState<Booking[]>([]);
  const [title, setTitle] = useState('');
  const [editingListingId, setEditingListingId] = useState<string | null>(null);
  const [editingChargerModelId, setEditingChargerModelId] = useState<string | null>(null);
  const [description, setDescription] = useState('');
  const [chargerManufacturers, setChargerManufacturers] = useState<Manufacturer[]>([]);
  const [chargerModels, setChargerModels] = useState<ChargerModel[]>([]);
  const [selectedManufacturer, setSelectedManufacturer] = useState<Manufacturer | null>(null);
  const [selectedCharger, setSelectedCharger] = useState<ChargerModel | null>(null);
  const [catalogueLoaded, setCatalogueLoaded] = useState(false);
  const [catalogueBusy, setCatalogueBusy] = useState(false);
  const [latitude, setLatitude] = useState('');
  const [longitude, setLongitude] = useState('');
  const [address, setAddress] = useState('');
  const [price, setPrice] = useState('');
  const [windowStart, setWindowStart] = useState('');
  const [windowEnd, setWindowEnd] = useState('');
  const [chargerConfirmed, setChargerConfirmed] = useState(false);
  const [safetyAcknowledged, setSafetyAcknowledged] = useState(false);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const activeTokenRef = useRef<string | null>(null);

  const load = useCallback(async (activeToken: string) => {
    try {
      const ownListings = await api.getMyListings(activeToken);
      const bookings = await api.getOwnerBookings(activeToken);
      const windows = await Promise.all(ownListings.map(async (listing) => [
        listing.id, await api.getAvailability(activeToken, listing.id),
      ] as const));
      if (activeTokenRef.current !== activeToken) return;
      setListings(ownListings);
      setOwnerBookings(bookings);
      setAvailability(Object.fromEntries(windows));
    } catch (error) {
      if (activeTokenRef.current === activeToken) setMessage(error instanceof Error ? error.message : 'Could not load your listings.');
    }
  }, []);

  useFocusEffect(useCallback(() => {
    let mounted = true;
    void readSessionToken().then((savedToken) => {
      if (!mounted) return;
      if (activeTokenRef.current !== savedToken) {
        activeTokenRef.current = savedToken;
        setListings([]);
        setAvailability({});
        setOwnerBookings([]);
        setTitle('');
        setEditingListingId(null);
        setEditingChargerModelId(null);
        setDescription('');
        setChargerManufacturers([]);
        setChargerModels([]);
        setSelectedManufacturer(null);
        setSelectedCharger(null);
        setCatalogueLoaded(false);
        setLatitude('');
        setLongitude('');
        setAddress('');
        setPrice('');
        setWindowStart('');
        setWindowEnd('');
        setChargerConfirmed(false);
        setSafetyAcknowledged(false);
        setMessage('');
        setBusy(false);
        setCatalogueBusy(false);
      }
      setToken(savedToken);
      if (savedToken) void load(savedToken);
    });
    return () => { mounted = false; };
  }, [load]));

  useEffect(() => {
    if (Platform.OS !== 'web' || typeof window === 'undefined') return;
    const syncSession = () => {
      void readSessionToken().then((savedToken) => {
        if (activeTokenRef.current === savedToken) return;
        activeTokenRef.current = savedToken;
        setToken(savedToken);
        if (savedToken) void load(savedToken);
      });
    };
    window.addEventListener(SESSION_CHANGE_EVENT, syncSession);
    return () => window.removeEventListener(SESSION_CHANGE_EVENT, syncSession);
  }, [load]);

  async function submit() {
    if (!token) {
      router.push('/account');
      return;
    }
    const lat = Number(latitude);
    const lon = Number(longitude);
    const hourlyRupees = Number(price);
    if (!title.trim() || (!selectedCharger && !editingChargerModelId && !description.trim()) || !address.trim() || !latitude.trim() || !longitude.trim() || !price.trim() || !chargerConfirmed || !safetyAcknowledged ||
        !Number.isFinite(lat) || lat < -90 || lat > 90 || !Number.isFinite(lon) || lon < -180 || lon > 180 ||
        !Number.isFinite(hourlyRupees) || hourlyRupees < 0) {
      setMessage('Complete each field and confirm the charger and safety acknowledgement.');
      return;
    }
    setBusy(true);
    setMessage('');
    try {
      const listingInput = {
        title: title.trim(), chargerModelId: selectedCharger?.id ?? editingChargerModelId,
        manualChargerDescription: description.trim() || null, latitude: lat, longitude: lon,
        privateAddress: address.trim(), pricePerHourPaise: Math.round(hourlyRupees * 100),
        physicalChargerConfirmed: chargerConfirmed, safetyRequirementsAcknowledged: safetyAcknowledged,
      };
      if (editingListingId) await api.updateListing(token, editingListingId, listingInput);
      else await api.createListing(token, listingInput);
      if (activeTokenRef.current !== token) return;
      setTitle('');
      setEditingListingId(null);
      setEditingChargerModelId(null);
      setDescription('');
      setSelectedCharger(null);
      setSelectedManufacturer(null);
      setAddress('');
      setPrice('');
      setChargerConfirmed(false);
      setSafetyAcknowledged(false);
      setMessage(editingListingId
        ? 'Changes submitted. The listing is paused and returned to staff review.'
        : 'Submitted. Your listing stays paused and private while it awaits review.');
      await load(token);
    } catch (error) {
      if (activeTokenRef.current === token) setMessage(error instanceof ApiError ? error.message : 'Could not submit this listing.');
    } finally {
      if (activeTokenRef.current === token) setBusy(false);
    }
  }

  async function openChargerCatalogue() {
    setCatalogueBusy(true);
    setMessage('');
    try {
      const page = await api.getChargerManufacturers();
      setChargerManufacturers(page.items);
      setCatalogueLoaded(true);
      setSelectedManufacturer(null);
      setChargerModels([]);
      if (page.items.length === 0) setMessage('The charger catalogue has no manufacturers yet. Describe the label text below for manual staff review; this will not establish compatibility.');
    } catch (error) {
      setMessage(error instanceof ApiError ? error.message : 'Could not load the charger catalogue. You can still submit the label text for manual review.');
    } finally {
      setCatalogueBusy(false);
    }
  }

  async function editListing(listing: ChargerListing) {
    if (!token) return;
    setBusy(true);
    setMessage('');
    try {
      const details = await api.getMyListingDetails(token, listing.id);
      if (activeTokenRef.current !== token) return;
      setEditingListingId(listing.id);
      setEditingChargerModelId(details.chargerModelId);
      setTitle(details.title);
      setDescription(details.manualChargerDescription ?? '');
      setSelectedCharger(null);
      setSelectedManufacturer(null);
      setLatitude(details.latitude?.toString() ?? '');
      setLongitude(details.longitude?.toString() ?? '');
      setAddress(details.privateAddress ?? '');
      setPrice((details.pricePerHourPaise / 100).toString());
      setChargerConfirmed(true);
      setSafetyAcknowledged(true);
      setMessage('Edit the details below. Saving changes sends the listing back for staff review.');
    } catch (error) {
      if (activeTokenRef.current === token) setMessage(error instanceof ApiError ? error.message : 'Could not load this listing for editing.');
    } finally {
      if (activeTokenRef.current === token) setBusy(false);
    }
  }

  async function chooseChargerManufacturer(manufacturer: Manufacturer) {
    setCatalogueBusy(true);
    setMessage('');
    try {
      const page = await api.getChargerModels(manufacturer.id);
      setSelectedManufacturer(manufacturer);
      setChargerModels(page.items);
      if (page.items.length === 0) setMessage(`No charger models are listed for ${manufacturer.displayName} yet. Use the manual review field if needed.`);
    } catch (error) {
      setMessage(error instanceof ApiError ? error.message : 'Could not load charger models. You can use the manual review field.');
    } finally {
      setCatalogueBusy(false);
    }
  }

  async function pause(listing: ChargerListing) {
    if (!token) return;
    setBusy(true);
    try {
      const updated = await api.pauseListing(token, listing.id);
      if (activeTokenRef.current !== token) return;
      setListings((items) => items.map((item) => item.id === updated.id ? updated : item));
    } catch (error) {
      if (activeTokenRef.current === token) setMessage(error instanceof Error ? error.message : 'Could not pause listing.');
    } finally {
      if (activeTokenRef.current === token) setBusy(false);
    }
  }

  async function addAvailability(listing: ChargerListing) {
    if (!token) return;
    const startAt = new Date(windowStart);
    const endAt = new Date(windowEnd);
    if (!windowStart.trim() || !windowEnd.trim() || !Number.isFinite(startAt.getTime()) || !Number.isFinite(endAt.getTime())) {
      setMessage('Enter valid local start and end date/time values.');
      return;
    }
    setBusy(true);
    setMessage('');
    try {
      const created = await api.addAvailability(token, listing.id, startAt.toISOString(), endAt.toISOString());
      if (activeTokenRef.current !== token) return;
      setAvailability((current) => ({ ...current, [listing.id]: [...(current[listing.id] ?? []), created].sort((a, b) => a.startAt.localeCompare(b.startAt)) }));
      setWindowStart('');
      setWindowEnd('');
      setMessage('Availability window added.');
    } catch (error) {
      if (activeTokenRef.current === token) setMessage(error instanceof Error ? error.message : 'Could not add availability.');
    } finally {
      if (activeTokenRef.current === token) setBusy(false);
    }
  }

  async function activate(listing: ChargerListing) {
    if (!token) return;
    setBusy(true);
    setMessage('');
    try {
      const updated = await api.activateListing(token, listing.id);
      if (activeTokenRef.current !== token) return;
      setListings((items) => items.map((item) => item.id === updated.id ? updated : item));
      setMessage('Listing activated. Discovery will only show it when a matching availability window exists.');
    } catch (error) {
      if (activeTokenRef.current === token) setMessage(error instanceof Error ? error.message : 'Could not activate listing.');
    } finally {
      if (activeTokenRef.current === token) setBusy(false);
    }
  }

  async function removeAvailability(listing: ChargerListing, window: AvailabilityWindow) {
    if (!token) return;
    setBusy(true);
    setMessage('');
    try {
      await api.removeAvailability(token, listing.id, window.id);
      if (activeTokenRef.current !== token) return;
      setAvailability((current) => ({
        ...current,
        [listing.id]: (current[listing.id] ?? []).filter((item) => item.id !== window.id),
      }));
      setMessage('Availability window removed.');
    } catch (error) {
      if (activeTokenRef.current === token) setMessage(error instanceof ApiError ? error.message : 'Could not remove this availability window.');
    } finally {
      if (activeTokenRef.current === token) setBusy(false);
    }
  }

  async function decideBooking(booking: Booking, decision: 'ACCEPT' | 'REJECT') {
    if (!token) return;
    setBusy(true);
    setMessage('');
    try {
      await api.decideOwnerBooking(token, booking.id, decision);
      if (activeTokenRef.current !== token) return;
      setMessage(decision === 'ACCEPT' ? 'Request accepted. The driver still needs payment; this is not a confirmed booking.' : 'Request declined.');
      await load(token);
    } catch (error) { if (activeTokenRef.current === token) setMessage(error instanceof ApiError ? error.message : 'Could not update this booking request.'); }
    finally { if (activeTokenRef.current === token) setBusy(false); }
  }

  async function confirmSession(booking: Booking, action: 'ARRIVE' | 'START' | 'COMPLETE') {
    if (!token) return;
    setBusy(true);
    setMessage('');
    try {
      await api.confirmBookingSession(token, booking.id, action);
      if (activeTokenRef.current !== token) return;
      setMessage(action === 'ARRIVE' ? 'Your arrival is recorded. The driver must also confirm arrival.'
        : action === 'START' ? 'Session start recorded.' : 'Completion recorded. The driver must also confirm completion.');
      await load(token);
    } catch (error) { if (activeTokenRef.current === token) setMessage(error instanceof ApiError ? error.message : 'Could not update the charging session.'); }
    finally { if (activeTokenRef.current === token) setBusy(false); }
  }

  return (
    <SafeAreaView style={styles.safe}>
      <ScrollView contentContainerStyle={styles.page} keyboardShouldPersistTaps="handled">
        <Pressable accessibilityRole="button" onPress={() => router.back()}><Text style={styles.back}>‹  Back</Text></Pressable>
        <Text style={styles.eyebrow}>OWNER PORTAL</Text>
        <Text style={styles.heading}>Share your charger</Text>
        <Text style={styles.intro}>Share a home charger with a nearby EV driver. New listings stay private until review is complete.</Text>
        <View style={styles.workflowCard}>
          <Text style={styles.workflowTitle}>From charger to booking</Text>
          <View style={styles.workflowSteps}>
            <WorkflowStep number="01" label="Submit details" />
            <View style={styles.workflowLine} />
            <WorkflowStep number="02" label="Staff review" />
            <View style={styles.workflowLine} />
            <WorkflowStep number="03" label="Set availability" />
          </View>
          <Text style={styles.workflowNote}>A reviewed listing stays paused until you add a schedule and activate it.</Text>
        </View>
        {!token ? (
          <View style={styles.card}>
            <Text style={styles.cardTitle}>Manage your shared charger</Text>
            <Text style={styles.body}>Sign in to submit a listing, set availability, and respond to driver requests.</Text>
            <Action label="Go to account" onPress={() => router.push('/account')} />
          </View>
        ) : (
          <>
            <View style={styles.card}>
              <View style={styles.formHeading}>
                <View style={styles.formStep}><Text style={styles.formStepText}>01</Text></View>
                <View style={styles.formHeadingCopy}>
              <Text style={styles.cardTitle}>{editingListingId ? 'Edit charger details' : 'Tell us about your charger'}</Text>
                  <Text style={styles.help}>Choose the closest catalogue record when available. Catalogue selection does not verify the physical charger; approval is required before a listing can be booked.</Text>
                </View>
              </View>
              <Field label="Listing name" value={title} onChangeText={setTitle} placeholder="e.g. Home charger" />
              <Text style={styles.fieldGroupTitle}>Charger catalogue</Text>
              {selectedCharger ? (
                <View style={styles.selectedCharger}>
                  <Text style={styles.selectedChargerTitle}>{selectedCharger.manufacturerName} · {selectedCharger.displayName}</Text>
                  <Text style={styles.help}>Catalogue status: {selectedCharger.catalogueStatus}{selectedCharger.hardwareRevision ? ` · revision ${selectedCharger.hardwareRevision}` : ''}</Text>
                  <Pressable accessibilityRole="button" onPress={() => { setSelectedCharger(null); setEditingChargerModelId(null); }}><Text style={styles.changeChoice}>Change charger selection</Text></Pressable>
                </View>
              ) : (
                <>
                  {editingChargerModelId && <Text style={styles.help}>Current catalogue charger will be kept unless you choose a replacement.</Text>}
                  {!selectedManufacturer && <Action label={catalogueBusy ? 'Loading catalogue…' : catalogueLoaded ? 'Reload charger catalogue' : 'Browse charger catalogue'} onPress={() => void openChargerCatalogue()} disabled={catalogueBusy} secondary />}
                  {catalogueLoaded && !selectedManufacturer && chargerManufacturers.map((manufacturer) => (
                    <Choice key={manufacturer.id} label={manufacturer.displayName} onPress={() => void chooseChargerManufacturer(manufacturer)} />
                  ))}
                  {selectedManufacturer && <>
                    <Pressable accessibilityRole="button" onPress={() => { setSelectedManufacturer(null); setChargerModels([]); }}><Text style={styles.changeChoice}>‹ All charger manufacturers · {selectedManufacturer.displayName}</Text></Pressable>
                    {chargerModels.map((model) => <Choice key={model.id} label={`${model.displayName}${model.hardwareRevision ? ` · ${model.hardwareRevision}` : ''}`} onPress={() => { setSelectedCharger(model); setEditingChargerModelId(model.id); setDescription(''); setMessage(''); }} />)}
                  </>}
                  {catalogueLoaded && selectedManufacturer && chargerModels.length === 0 && !catalogueBusy && <Text style={styles.help}>No models are listed for this manufacturer yet.</Text>}
                </>
              )}
              <Field label="Manual charger details or label text (if not listed)" value={description} onChangeText={(value) => { setDescription(value); if (value) { setSelectedCharger(null); setEditingChargerModelId(null); } }} placeholder="Brand, model, or what the label says" multiline />
              <Text style={styles.help}>Manual details help staff review unidentified equipment; they do not establish compatibility.</Text>
              <Text style={styles.fieldGroupTitle}>Location and price</Text>
              <View style={styles.row}>
                <Field label="Latitude" value={latitude} onChangeText={setLatitude} placeholder="17.385" keyboardType="decimal-pad" />
                <Field label="Longitude" value={longitude} onChangeText={setLongitude} placeholder="78.487" keyboardType="decimal-pad" />
              </View>
              <Text style={styles.help}>Coordinates are stored privately; browsing will use an approximate area.</Text>
              <Field label="Exact address (private)" value={address} onChangeText={setAddress} placeholder="Address shown only to you" multiline />
              <Field label="Price per hour (₹)" value={price} onChangeText={setPrice} placeholder="e.g. 50" keyboardType="decimal-pad" />
              <Text style={styles.fieldGroupTitle}>Safety confirmation</Text>
              <Check label="I confirm this is the physical charger I have." selected={chargerConfirmed} onPress={() => setChargerConfirmed(!chargerConfirmed)} />
              <Check label="I acknowledge that charger use and paid sharing must follow applicable safety requirements." selected={safetyAcknowledged} onPress={() => setSafetyAcknowledged(!safetyAcknowledged)} />
              <Action label={busy ? 'Saving…' : editingListingId ? 'Save changes for review' : 'Submit for review'} onPress={() => void submit()} disabled={busy} />
              {editingListingId && <Action label="Cancel edit" secondary onPress={() => { setEditingListingId(null); setEditingChargerModelId(null); setTitle(''); setDescription(''); setSelectedCharger(null); setLatitude(''); setLongitude(''); setAddress(''); setPrice(''); setMessage('Edit cancelled.'); }} disabled={busy} />}
              {busy && <ActivityIndicator color={GREEN} />}
              {!!message && <Text accessibilityRole="alert" style={styles.message}>{message}</Text>}
            </View>
            <Text style={styles.section}>Your listings</Text>
            {!listings.length ? (
              <View style={styles.emptyCard}>
                <Text style={styles.emptyTitle}>No chargers listed yet</Text>
                <Text style={styles.help}>Start with the charger details above. Your exact address stays private during review.</Text>
              </View>
            ) : listings.map((listing) => (
              <View key={listing.id} style={styles.listing}>
                <View style={styles.listingHead}>
                  <Text style={styles.listingTitle}>{listing.title}</Text>
                  <Text style={[styles.listingStatus, listing.listingStatus === 'ACTIVE' && styles.listingStatusActive]}>{listing.listingStatus.replace('_', ' ')}</Text>
                </View>
                <Text style={styles.help}>{ownerListingGuidance(listing)}</Text>
                <Text style={styles.help}>₹{(listing.pricePerHourPaise / 100).toFixed(2)} per hour · approximate area {listing.approximateLatitude.toFixed(2)}, {listing.approximateLongitude.toFixed(2)}</Text>
                <Action label="Edit charger details" secondary onPress={() => void editListing(listing)} disabled={busy} />
                {(availability[listing.id] ?? []).map((window) => (
                  <View key={window.id}>
                    <Text style={styles.slot}>{new Date(window.startAt).toLocaleString()} – {new Date(window.endAt).toLocaleString()} · {window.minimumDurationMinutes}–{window.maximumDurationMinutes} min sessions</Text>
                    {new Date(window.startAt).getTime() > Date.now() && <Action label="Remove schedule" secondary
                      onPress={() => void removeAvailability(listing, window)} disabled={busy} />}
                  </View>
                ))}
                {listing.verificationStatus === 'VERIFIED' && (
                  <>
                    <Text style={styles.label}>Availability time zone: {Intl.DateTimeFormat().resolvedOptions().timeZone}</Text>
                    <LocalDateTimeField label="Availability starts" value={windowStart} onChangeText={setWindowStart} />
                    <LocalDateTimeField label="Availability ends" value={windowEnd} onChangeText={setWindowEnd} />
                    <Action label={busy ? 'Saving…' : 'Add availability window'} onPress={() => void addAvailability(listing)} disabled={busy} />
                    {listing.listingStatus === 'PAUSED' && <Action label={busy ? 'Activating…' : 'Activate listing'} onPress={() => void activate(listing)} disabled={busy} />}
                  </>
                )}
                {listing.listingStatus !== 'PAUSED' && <Action label="Pause listing" onPress={() => void pause(listing)} disabled={busy} />}
              </View>
            ))}
            <Text style={styles.section}>Booking requests</Text>
            <Text style={styles.help}>Accepting a request starts a short payment window. It does not confirm a paid booking.</Text>
            {!ownerBookings.length ? <Text style={styles.help}>No owner requests yet.</Text> : ownerBookings.map((booking) => (
              <View key={booking.id} style={styles.listing}>
                <Text style={styles.listingTitle}>{booking.listingTitle}</Text>
                <Text style={styles.help}>Ref {booking.reference} · {booking.status.replaceAll('_', ' ')}</Text>
                <Text style={styles.slot}>{new Date(booking.startAt).toLocaleString()} – {new Date(booking.endAt).toLocaleString()} · ₹{(booking.quotedTotalPaise / 100).toFixed(2)} estimate</Text>
                {booking.status === 'PENDING_OWNER' && <View style={styles.row}>
                  <View style={styles.actionCell}><Action label={busy ? 'Saving…' : 'Accept request'} onPress={() => void decideBooking(booking, 'ACCEPT')} disabled={busy} /></View>
                  <View style={styles.actionCell}><Action label={busy ? 'Saving…' : 'Decline'} onPress={() => void decideBooking(booking, 'REJECT')} disabled={busy} /></View>
                </View>}
                {booking.status === 'CONFIRMED' && !booking.ownerArrived && <Action label={busy ? 'Saving…' : 'Confirm my arrival'} onPress={() => void confirmSession(booking, 'ARRIVE')} disabled={busy} />}
                {booking.status === 'CONFIRMED' && booking.ownerArrived && <Text style={styles.help}>Arrival recorded · waiting for driver</Text>}
                {booking.status === 'ARRIVED' && <Action label={busy ? 'Saving…' : 'Confirm session start'} onPress={() => void confirmSession(booking, 'START')} disabled={busy} />}
                {booking.status === 'IN_PROGRESS' && !booking.ownerCompleted && <Action label={busy ? 'Saving…' : 'Confirm session completion'} onPress={() => void confirmSession(booking, 'COMPLETE')} disabled={busy} />}
                {booking.status === 'IN_PROGRESS' && booking.ownerCompleted && <Text style={styles.help}>Completion recorded · waiting for driver</Text>}
                <Action label="Get help with this booking" onPress={() => router.push({ pathname: '/support', params: { bookingId: booking.id } })} />
              </View>
            ))}
            <Text style={styles.section}>Earnings and payouts</Text>
            <View style={styles.emptyCard}>
              <Text style={styles.emptyTitle}>Payments are simulated</Text>
              <Text style={styles.help}>This demo does not transfer money. Owner earnings, fees, payout method, and settlement status are not connected yet; they will appear here after payment and payout services are configured.</Text>
            </View>
          </>
        )}
      </ScrollView>
      <PrimaryTabBar active="host" />
    </SafeAreaView>
  );
}

function Field(props: { label: string; value: string; onChangeText: (value: string) => void; placeholder: string; multiline?: boolean; keyboardType?: 'decimal-pad' }) {
  const styles = useThemeStyles(baseStyles);
  return <View style={styles.field}><Text style={styles.label}>{props.label}</Text><TextInput accessibilityLabel={props.label} value={props.value} onChangeText={props.onChangeText} placeholder={props.placeholder} keyboardType={props.keyboardType} multiline={props.multiline} style={[styles.input, props.multiline && styles.multiline]} /></View>;
}

function Choice({ label, onPress }: { label: string; onPress: () => void }) {
  const styles = useThemeStyles(baseStyles);
  return <Pressable accessibilityRole="button" onPress={onPress} style={styles.choice}><Text style={styles.choiceText}>{label}</Text><Text style={styles.choiceArrow}>›</Text></Pressable>;
}

function Check(props: { label: string; selected: boolean; onPress: () => void }) {
  const styles = useThemeStyles(baseStyles);
  return <Pressable accessibilityRole="checkbox" accessibilityState={{ checked: props.selected }} onPress={props.onPress} style={styles.check}><Text style={styles.box}>{props.selected ? '✓' : ''}</Text><Text style={styles.checkText}>{props.label}</Text></Pressable>;
}

function Action(props: { label: string; onPress: () => void; disabled?: boolean; secondary?: boolean }) {
  const styles = useThemeStyles(baseStyles);
  return <Pressable accessibilityRole="button" disabled={props.disabled} onPress={props.onPress} style={[styles.action, props.secondary && styles.actionSecondary, props.disabled && styles.disabled]}><Text style={[styles.actionText, props.secondary && styles.actionSecondaryText]}>{props.label}</Text></Pressable>;
}

function WorkflowStep({ number, label }: { number: string; label: string }) {
  const styles = useThemeStyles(baseStyles);
  return <View style={styles.workflowStep}><Text style={styles.workflowNumber}>{number}</Text><Text style={styles.workflowLabel}>{label}</Text></View>;
}

function ownerListingGuidance(listing: ChargerListing): string {
  if (listing.verificationStatus === 'PENDING_REVIEW') return 'Waiting for staff review · private and paused until approved.';
  if (listing.verificationStatus === 'REJECTED') return 'Not approved. Contact support for guidance before submitting another listing.';
  if (listing.listingStatus === 'ACTIVE') return 'Active · drivers see it only when vehicle, area, and schedule match.';
  if (listing.verificationStatus === 'VERIFIED') return 'Reviewed · add a future availability window, then activate when ready.';
  return 'Paused · not visible to drivers.';
}

const baseStyles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: '#f8faf8' }, page: { width: '100%', maxWidth: 680, alignSelf: 'center', padding: 22, paddingBottom: 48 },
  back: { color: GREEN, fontWeight: '700', paddingVertical: 8 }, eyebrow: { color: GREEN, fontSize: 11, letterSpacing: 1.6, fontWeight: '800', marginTop: 10 },
  heading: { color: INK, fontWeight: '800', fontSize: 29, marginTop: 5 }, intro: { color: MUTED, fontSize: 14, lineHeight: 21, marginTop: 8, marginBottom: 18 },
  workflowCard: { backgroundColor: '#173f31', borderRadius: 17, padding: 14, marginBottom: 17 }, workflowTitle: { color: '#fff', fontSize: 12, fontWeight: '800' }, workflowSteps: { flexDirection: 'row', alignItems: 'center', marginTop: 13 }, workflowStep: { minWidth: 70, alignItems: 'center', gap: 4 }, workflowNumber: { color: '#c8e6d1', fontSize: 9, fontWeight: '800' }, workflowLabel: { color: '#fff', fontSize: 9, fontWeight: '700', textAlign: 'center' }, workflowLine: { flex: 1, height: 1, backgroundColor: '#527362', marginHorizontal: 4, marginBottom: 12 }, workflowNote: { color: '#d7e6dc', fontSize: 10, lineHeight: 15, marginTop: 11 },
  card: { backgroundColor: '#fff', borderRadius: 16, borderColor: '#e3eae5', borderWidth: 1, padding: 16, marginBottom: 20 }, body: { color: INK, fontSize: 14, marginBottom: 12 },
  selectedCharger: { backgroundColor: '#edf5ef', borderRadius: 11, padding: 12, marginVertical: 5 }, selectedChargerTitle: { color: INK, fontSize: 13, fontWeight: '800' }, changeChoice: { color: GREEN, fontSize: 12, fontWeight: '800', paddingVertical: 8 }, choice: { minHeight: 42, flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', paddingHorizontal: 8, borderBottomWidth: 1, borderBottomColor: '#f0f3f1' }, choiceText: { color: INK, fontSize: 12, fontWeight: '600', flex: 1 }, choiceArrow: { color: GREEN, fontSize: 20, marginLeft: 8 },
  cardTitle: { color: INK, fontSize: 14, fontWeight: '800' }, formHeading: { flexDirection: 'row', alignItems: 'center', gap: 10, marginBottom: 7 }, formStep: { width: 34, height: 34, borderRadius: 12, backgroundColor: '#edf5ef', alignItems: 'center', justifyContent: 'center' }, formStepText: { color: GREEN, fontSize: 11, fontWeight: '800' }, formHeadingCopy: { flex: 1 }, fieldGroupTitle: { color: INK, fontSize: 11, fontWeight: '800', marginTop: 7, marginBottom: 3 },
  field: { marginBottom: 13, flex: 1 }, label: { color: INK, fontSize: 12, fontWeight: '700', marginBottom: 6 }, input: { borderWidth: 1, borderColor: '#dfe7e1', borderRadius: 10, padding: 11, color: INK, backgroundColor: '#fff', fontSize: 14 }, multiline: { minHeight: 68, textAlignVertical: 'top' },
  row: { flexDirection: 'row', gap: 10 }, actionCell: { flex: 1 }, help: { color: MUTED, fontSize: 11, lineHeight: 16, marginTop: -5, marginBottom: 12 }, check: { flexDirection: 'row', alignItems: 'flex-start', gap: 9, marginVertical: 7 }, box: { borderColor: GREEN, borderWidth: 1, borderRadius: 4, width: 19, height: 19, textAlign: 'center', color: GREEN, fontWeight: '800' }, checkText: { color: INK, fontSize: 12, lineHeight: 18, flex: 1 },
  action: { backgroundColor: GREEN, borderRadius: 11, alignItems: 'center', paddingVertical: 12, paddingHorizontal: 14, marginTop: 12 }, actionText: { color: '#fff', fontSize: 13, fontWeight: '800' }, actionSecondary: { backgroundColor: '#fff', borderWidth: 1, borderColor: '#dfe7e1' }, actionSecondaryText: { color: GREEN }, disabled: { opacity: 0.55 }, message: { color: GREEN, fontSize: 12, lineHeight: 17, marginTop: 12 }, section: { color: INK, fontSize: 18, fontWeight: '800', marginBottom: 10 }, listing: { backgroundColor: '#fff', borderRadius: 14, borderColor: '#e3eae5', borderWidth: 1, padding: 14, marginBottom: 10 }, listingTitle: { color: INK, fontSize: 15, fontWeight: '800', marginBottom: 5 },
  slot: { color: INK, fontSize: 12, lineHeight: 18, backgroundColor: '#eff5f1', borderRadius: 8, padding: 8, marginVertical: 4 }, emptyCard: { backgroundColor: '#fff', borderColor: '#e3eae5', borderWidth: 1, borderRadius: 14, padding: 14 }, emptyTitle: { color: INK, fontWeight: '800', fontSize: 13, marginBottom: 6 }, listingHead: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 }, listingStatus: { color: '#85611f', backgroundColor: '#fff5e2', borderRadius: 9, paddingHorizontal: 8, paddingVertical: 5, fontSize: 9, fontWeight: '800' }, listingStatusActive: { color: GREEN, backgroundColor: '#edf5ef' },
});
