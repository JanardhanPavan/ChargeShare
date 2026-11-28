import { useCallback, useEffect, useRef, useState } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { router, useFocusEffect } from 'expo-router';
import { SafeAreaView } from 'react-native-safe-area-context';
import type { Metadata } from 'expo-router/server';
import { ApiError, api, type ChargerListingDetails, type ChargerSearchResponse, type GarageVehicle } from '../services/api';
import { readSessionToken } from '../services/session';
import PrimaryTabBar from '../components/PrimaryTabBar';
import LocalDateTimeField from '../components/LocalDateTimeField';
import { useThemeStyles } from '../preferences/Appearance';
import { mapMarkerPosition } from '../discovery/mapProjection';
import { formatLocalDateTime } from '../discovery/localDateTime';

const INK = '#15251f';
const MUTED = '#68766f';
const GREEN = '#176b4d';
const PALE = '#eff5f1';
const SEARCH_FRESHNESS_MS = 5 * 60_000;

export function generateMetadata(): Metadata {
  const title = 'ChargeShare | Find and share EV chargers';
  const description = 'Discover compatible private EV chargers, compare availability, and request a booking from a local host.';
  return {
    title,
    description,
    openGraph: { title, description, type: 'website' },
  };
}

export default function DiscoveryScreen() {
  const styles = useThemeStyles(baseStyles);
  const [token, setToken] = useState<string | null>(null);
  const [vehicles, setVehicles] = useState<GarageVehicle[]>([]);
  const [vehicleYearId, setVehicleYearId] = useState('');
  const [vehicleId, setVehicleId] = useState('');
  const [latitude, setLatitude] = useState('');
  const [longitude, setLongitude] = useState('');
  const [radiusChoice, setRadiusChoice] = useState<'5' | '10' | 'custom'>('5');
  const [customRadius, setCustomRadius] = useState('15');
  const [startLocal, setStartLocal] = useState(() => formatLocalDateTime(new Date(Date.now() + 60 * 60_000)));
  const [endLocal, setEndLocal] = useState(() => formatLocalDateTime(new Date(Date.now() + 2 * 60 * 60_000)));
  const [results, setResults] = useState<ChargerSearchResponse | null>(null);
  const [sort, setSort] = useState<'DISTANCE' | 'PRICE' | 'RATING' | 'AVAILABILITY'>('DISTANCE');
  const [maximumPriceRupees, setMaximumPriceRupees] = useState('');
  const [resultsView, setResultsView] = useState<'list' | 'map'>('list');
  const [selectedMapListingId, setSelectedMapListingId] = useState<string | null>(null);
  const [resultsFetchedAt, setResultsFetchedAt] = useState<number | null>(null);
  const [resultsStale, setResultsStale] = useState(false);
  const [clockNow, setClockNow] = useState(0);
  const [loadingLocation, setLoadingLocation] = useState(false);
  const [searching, setSearching] = useState(false);
  const [requestingListing, setRequestingListing] = useState<string | null>(null);
  const [message, setMessage] = useState('');
  const idempotencyKeys = useRef(new Map<string, string>());

  useEffect(() => {
    const timer = setInterval(() => setClockNow(Date.now()), 30_000);
    return () => clearInterval(timer);
  }, []);

  useFocusEffect(useCallback(() => {
    let active = true;
    void readSessionToken().then(async (savedToken) => {
      if (!active) return;
      setToken(savedToken);
      if (!savedToken) return;
      try {
        const garage = await api.getVehicles(savedToken);
        if (!active) return;
        setVehicles(garage);
        const searchableVehicles = garage.filter((item) => item.vehicleModelYearId !== null);
        const vehicle = searchableVehicles.find((item) => item.catalogueStatus === 'VERIFIED') ?? searchableVehicles[0];
        if (vehicle?.vehicleModelYearId) { setVehicleYearId(vehicle.vehicleModelYearId); setVehicleId(vehicle.id); }
      } catch (error) {
        if (active) setMessage(error instanceof Error ? error.message : 'Could not load your garage.');
      }
    });
    return () => { active = false; };
  }, []));

  async function requestCurrentLocation() {
    setLoadingLocation(true);
    setMessage('');
    try {
      const Location = await import('expo-location');
      const permission = await Location.requestForegroundPermissionsAsync();
      if (permission.status !== 'granted') {
        setMessage('Location permission was not granted. Enter coordinates to search manually.');
        return;
      }
      const position = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced });
      setLatitude(position.coords.latitude.toFixed(5));
      setLongitude(position.coords.longitude.toFixed(5));
    } catch {
      setMessage('Could not read device location. Enter coordinates or try again.');
    } finally {
      setLoadingLocation(false);
    }
  }

  async function search(offset = 0, append = false) {
    const lat = Number(latitude);
    const lon = Number(longitude);
    const radiusKm = radiusChoice === 'custom' ? Number(customRadius) : Number(radiusChoice);
    const start = new Date(startLocal);
    const end = new Date(endLocal);
    const maximumPrice = maximumPriceRupees.trim() ? Number(maximumPriceRupees) : null;
    if (!token) return setMessage('Sign in to select a vehicle from your garage before searching.');
    if (!vehicleYearId) return setMessage('Add a vehicle in your account before searching for compatible chargers.');
    if (!latitude.trim() || !longitude.trim() || !Number.isFinite(lat) || lat < -90 || lat > 90 || !Number.isFinite(lon) || lon < -180 || lon > 180) {
      return setMessage('Set a valid search location using device location or manual coordinates.');
    }
    if (!Number.isFinite(radiusKm) || radiusKm < 1 || radiusKm > 100) return setMessage('Search radius must be between 1 and 100 km.');
    if (maximumPrice !== null && (!Number.isFinite(maximumPrice) || maximumPrice < 0 || maximumPrice > 1_000_000)) return setMessage('Maximum hourly price must be between ₹0 and ₹1,000,000.');
    if (!Number.isFinite(start.getTime()) || !Number.isFinite(end.getTime()) || end <= start || start <= new Date()) {
      return setMessage('Choose a future start and end time for your charging search.');
    }
    setSearching(true);
    setResultsStale(true);
    setMessage('');
    try {
      const response = await api.searchChargers({ latitude: lat, longitude: lon, radiusKm,
        vehicleModelYearId: vehicleYearId, startAt: start.toISOString(), endAt: end.toISOString(),
        offset, sort, ...(maximumPrice === null ? {} : { maximumPricePaise: Math.round(maximumPrice * 100) }) });
      setResults((current) => append && current ? { ...response, items: [...current.items, ...response.items] } : response);
      setResultsView('list');
      setSelectedMapListingId(response.items[0]?.listingId ?? null);
      setResultsFetchedAt(Date.now());
      setResultsStale(false);
    } catch (error) {
      setResultsStale(true);
      const detail = error instanceof ApiError ? error.message : 'Could not search for nearby chargers.';
      setMessage(results ? `${detail} Showing the last successful search as stale; booking is disabled until refresh.` : detail);
    } finally {
      setSearching(false);
    }
  }

  async function requestBooking(listingId: string) {
    const start = new Date(startLocal);
    const end = new Date(endLocal);
    if (!token || !vehicleId || !Number.isFinite(start.getTime()) || !Number.isFinite(end.getTime())) {
      setMessage('Sign in, choose a garage vehicle, and set a valid charging time before requesting a booking.');
      return;
    }
    const keyScope = `${listingId}:${vehicleId}:${start.toISOString()}:${end.toISOString()}`;
    let key = idempotencyKeys.current.get(keyScope);
    if (!key) {
      key = createIdempotencyKey();
      idempotencyKeys.current.set(keyScope, key);
    }
    setRequestingListing(listingId);
    setMessage('');
    try {
      const result = await api.createBooking(token, key, {
        listingId, userVehicleId: vehicleId, startAt: start.toISOString(), endAt: end.toISOString(),
      });
      idempotencyKeys.current.delete(keyScope);
      setMessage(`Request ${result.booking.reference} sent. Status: ${result.booking.status.replaceAll('_', ' ')}. No payment has been taken; the owner must respond first.`);
    } catch (error) {
      setMessage(error instanceof ApiError ? error.message : 'Could not send the booking request. Retry to safely repeat the same request.');
    } finally {
      setRequestingListing(null);
    }
  }

  const isCustomRadius = radiusChoice === 'custom';
  const currentStart = new Date(startLocal);
  const currentEnd = new Date(endLocal);
  const currentRadiusKm = radiusChoice === 'custom' ? Number(customRadius) : Number(radiusChoice);
  const currentMaximumPricePaise = maximumPriceRupees.trim() && Number.isFinite(Number(maximumPriceRupees))
    ? Math.round(Number(maximumPriceRupees) * 100) : null;
  const criteriaChanged = results !== null && (!Number.isFinite(currentStart.getTime()) || !Number.isFinite(currentEnd.getTime()) ||
    results.vehicleModelYearId !== vehicleYearId || results.latitude !== Number(latitude) ||
    results.longitude !== Number(longitude) || results.radiusKm !== currentRadiusKm ||
    new Date(results.startAt).getTime() !== currentStart.getTime() || new Date(results.endAt).getTime() !== currentEnd.getTime() ||
    results.sort !== sort || results.maximumPricePaise !== currentMaximumPricePaise);
  const staleResults = results !== null && (resultsStale || criteriaChanged || resultsFetchedAt === null ||
    clockNow - resultsFetchedAt >= SEARCH_FRESHNESS_MS);

  return (
    <SafeAreaView style={styles.safeArea}>
      <ScrollView contentContainerStyle={styles.page} keyboardShouldPersistTaps="handled">
        <View style={styles.topRow}>
          <View>
            <View style={styles.brandLine}>
              <View style={styles.brandMark}><Text style={styles.brandGlyph}>⚡</Text></View>
              <Text style={styles.eyebrow}>CHARGESHARE</Text>
            </View>
            <Text style={styles.heading}>Find your next charge</Text>
            <Text style={styles.subheading}>A nearby charger, shared by its owner.</Text>
          </View>
          <Pressable accessibilityRole="button" accessibilityLabel="Open account" onPress={() => router.push('/account')} style={styles.locationButton}>
            <Text style={styles.accountGlyph}>●</Text>
            <Text style={styles.locationText}>Account</Text>
          </Pressable>
        </View>

        <View style={styles.mapPreview} accessibilityLabel="Schematic map preview. Charger coverage is not live yet.">
          <View style={styles.mapParkOne} />
          <View style={styles.mapParkTwo} />
          <View style={[styles.mapRoad, styles.mapRoadOne]} />
          <View style={[styles.mapRoad, styles.mapRoadTwo]} />
          <View style={[styles.mapRoad, styles.mapRoadThree]} />
          <View style={[styles.mapRoad, styles.mapRoadFour]} />
          <View style={[styles.mapRoad, styles.mapRoadFive]} />
          <View style={styles.mapTopRow}>
            <View style={styles.mapTag}><Text style={styles.mapTagText}>AREA SEARCH</Text></View>
            <Pressable accessibilityRole="button" accessibilityLabel="Use my location" accessibilityState={{ busy: loadingLocation, disabled: loadingLocation }} disabled={loadingLocation} onPress={() => void requestCurrentLocation()} style={styles.mapLocate}>
              {loadingLocation ? <ActivityIndicator size="small" color={GREEN} /> : <Text style={styles.mapLocateGlyph}>◎</Text>}
            </Pressable>
          </View>
          <View style={styles.mapCrosshair}><View style={styles.mapDot} /></View>
          <View style={styles.mapCaption}>
            <Text style={styles.mapCaptionTitle}>{latitude && longitude ? 'Search area selected' : 'Choose an area to explore'}</Text>
            <Text style={styles.mapCaptionCopy}>Map preview · verified charger coverage is not live yet</Text>
          </View>
        </View>

        <View style={styles.demoNotice}>
          <Text style={styles.noticeMark}>i</Text>
          <Text style={styles.noticeText}>Owners approve requests first. A request is not confirmed until payment is complete.</Text>
        </View>

        {!token ? (
          <View style={styles.emptyState}>
            <Text style={styles.emptyTitle}>Sign in to search</Text>
            <Text style={styles.emptyCopy}>Choose a vehicle from your garage to check charger compatibility.</Text>
            <Action label="Open account" onPress={() => router.push('/account')} />
          </View>
        ) : vehicles.length === 0 ? (
          <View style={styles.emptyState}>
            <Text style={styles.emptyTitle}>Add a vehicle first</Text>
            <Text style={styles.emptyCopy}>Your garage is empty. Add a vehicle before searching.</Text>
            <Action label="Manage garage" onPress={() => router.push('/account')} />
          </View>
        ) : vehicles.every((vehicle) => vehicle.vehicleModelYearId === null) ? (
          <View style={styles.emptyState}>
            <Text style={styles.emptyTitle}>Add a verified catalogue vehicle</Text>
            <Text style={styles.emptyCopy}>Your manual vehicle details are saved, but charger matching needs a verified catalogue record. Add or choose one from your garage to search.</Text>
            <Action label="Manage garage" onPress={() => router.push('/account')} />
          </View>
        ) : (
          <>
            <Text style={styles.sectionTitle}>Choose a vehicle</Text>
            <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.vehicleRow}>
              {vehicles.filter((item) => item.vehicleModelYearId !== null).map((vehicle) => (
                <Pressable key={vehicle.id} accessibilityRole="radio" accessibilityState={{ checked: vehicleYearId === vehicle.vehicleModelYearId }}
                  onPress={() => { if (!vehicle.vehicleModelYearId) return; setVehicleYearId(vehicle.vehicleModelYearId); setVehicleId(vehicle.id); }} style={[styles.vehicleChip, vehicleId === vehicle.id && styles.selectedChip]}>
                  <Text style={styles.vehicleName}>{vehicle.label || `${vehicle.manufacturer} ${vehicle.model}`}</Text>
                  <Text style={styles.vehicleYear}>{vehicle.variant} · {vehicle.modelYear}</Text>
                </Pressable>
              ))}
            </ScrollView>

            <View style={styles.sectionHeader}>
              <Text style={styles.sectionTitle}>Search area</Text>
              <Pressable accessibilityRole="button" disabled={loadingLocation} onPress={() => void requestCurrentLocation()} style={styles.locateButton}>
                {loadingLocation ? <ActivityIndicator size="small" color={GREEN} /> : <Text style={styles.locateText}>Use my location</Text>}
              </Pressable>
            </View>
            <View style={styles.coordinateRow}>
              <Field label="Latitude" value={latitude} onChangeText={setLatitude} placeholder="17.3850" keyboardType="decimal-pad" />
              <Field label="Longitude" value={longitude} onChangeText={setLongitude} placeholder="78.4867" keyboardType="decimal-pad" />
            </View>

            <View style={styles.filterHeader}>
              <Text style={styles.sectionTitle}>Within</Text>
              <View style={styles.radiusGroup}>
                {(['5', '10', 'custom'] as const).map((value) => (
                  <Pressable key={value} accessibilityRole="radio" accessibilityState={{ checked: radiusChoice === value }}
                    onPress={() => setRadiusChoice(value)} style={[styles.radiusChip, radiusChoice === value && styles.radiusChipSelected]}>
                    <Text style={[styles.radiusText, radiusChoice === value && styles.radiusTextSelected]}>{value === 'custom' ? 'Custom' : `${value} km`}</Text>
                  </Pressable>
                ))}
              </View>
            </View>
            {isCustomRadius && <Field label="Custom radius (1–100 km)" value={customRadius} onChangeText={(value) => setCustomRadius(value.replace(/[^0-9.]/g, ''))} placeholder="15" keyboardType="decimal-pad" />}

            <Text style={styles.sectionTitle}>When do you need to charge?</Text>
            <Text style={styles.locationHint}>Times use your device time zone ({Intl.DateTimeFormat().resolvedOptions().timeZone}).</Text>
            <LocalDateTimeField label="Start date and time" value={startLocal} onChangeText={setStartLocal} />
            <LocalDateTimeField label="End date and time" value={endLocal} onChangeText={setEndLocal} />
            <Text style={styles.sectionTitle}>Sort results</Text>
            <View style={styles.radiusGroup}>
              {(['DISTANCE', 'PRICE', 'RATING', 'AVAILABILITY'] as const).map((value) => (
                <Pressable key={value} accessibilityRole="radio" accessibilityState={{ checked: sort === value }}
                  onPress={() => setSort(value)} style={[styles.radiusChip, sort === value && styles.radiusChipSelected]}>
                  <Text style={[styles.radiusText, sort === value && styles.radiusTextSelected]}>{value === 'DISTANCE' ? 'Closest' : value === 'PRICE' ? 'Lowest price' : value === 'RATING' ? 'Top rated' : 'Soonest'}</Text>
                </Pressable>
              ))}
            </View>
            <Field label="Maximum price per hour (₹, optional)" value={maximumPriceRupees}
              onChangeText={(value) => setMaximumPriceRupees(value.replace(/[^0-9.]/g, ''))} placeholder="No maximum" keyboardType="decimal-pad" />
            <Action label={searching ? 'Searching…' : 'Search chargers'} onPress={() => void search()} disabled={searching} />
            {searching && <ActivityIndicator color={GREEN} style={{ marginTop: 12 }} />}
          </>
        )}

        {!!message && <Text accessibilityRole="alert" style={styles.message}>{message}</Text>}

        {results && (
          <View style={styles.results}>
            <View style={styles.resultHeader}>
              <View>
                <Text style={styles.sectionTitle}>Nearby chargers</Text>
                <Text style={styles.resultCaption}>{results.total} scheduled option{results.total === 1 ? '' : 's'}</Text>
              </View>
              <Text style={styles.resultCount}>{results.items.length}</Text>
            </View>
            {resultsFetchedAt !== null && <Text style={[styles.freshness, staleResults && styles.staleFreshness]}>
              {staleResults
                ? `Stale search from ${new Date(resultsFetchedAt).toLocaleTimeString()}. Refresh before requesting a charger.`
                : `Search updated ${new Date(resultsFetchedAt).toLocaleTimeString()}. Refresh within 5 minutes to keep results current.`}
            </Text>}
            <Text style={styles.locationHint}>{results.availabilityNote}</Text>
            {!results.items.length ? (
              <View style={styles.emptyState}>
                <Text style={styles.emptyTitle}>No scheduled chargers found</Text>
                <Text style={styles.emptyCopy}>Try a wider radius or another time window.</Text>
              </View>
            ) : (
              <>
                <View style={styles.resultsToggle} accessibilityRole="tablist" accessibilityLabel="Choose charger results view">
                  {(['list', 'map'] as const).map((view) => (
                    <Pressable key={view} accessibilityRole="tab" accessibilityState={{ selected: resultsView === view }}
                      onPress={() => setResultsView(view)} style={[styles.resultsToggleButton, resultsView === view && styles.resultsToggleSelected]}>
                      <Text style={[styles.resultsToggleText, resultsView === view && styles.resultsToggleTextSelected]}>{view === 'list' ? 'List' : 'Map'}</Text>
                    </Pressable>
                  ))}
                </View>
                {resultsView === 'list' ? results.items.map((charger) => (
                  <ChargerCard key={`${charger.listingId}-${charger.availabilityStart}`} charger={charger} stale={staleResults}
                    requesting={requestingListing === charger.listingId} requestDisabled={requestingListing !== null}
                    onRequest={() => void requestBooking(charger.listingId)} />
                )) : (
                  <>
                    <View style={styles.resultsMap} accessibilityLabel="Schematic map of charger results. Markers are approximate and do not show live streets.">
                      <View style={styles.mapParkOne} />
                      <View style={styles.mapParkTwo} />
                      <View style={[styles.mapRoad, styles.mapRoadOne]} />
                      <View style={[styles.mapRoad, styles.mapRoadTwo]} />
                      <View style={[styles.mapRoad, styles.mapRoadThree]} />
                      <View style={[styles.mapRoad, styles.mapRoadFour]} />
                      <View style={[styles.mapRoad, styles.mapRoadFive]} />
                      <View style={styles.mapRadius} />
                      <View style={styles.mapCenterDot} />
                      {results.items.map((charger, index) => {
                        const marker = mapMarkerPosition(charger.approximateLatitude, charger.approximateLongitude,
                          results.latitude, results.longitude, results.radiusKm);
                        const selected = selectedMapListingId === charger.listingId;
                        return (
                          <Pressable key={`${charger.listingId}-${charger.availabilityStart}`} accessibilityRole="button"
                            accessibilityLabel={`Show ${charger.title}, approximately ${charger.distanceKm.toFixed(1)} kilometers away`}
                            onPress={() => setSelectedMapListingId(charger.listingId)}
                            style={[styles.mapResultPin, marker, selected && styles.mapResultPinSelected]}>
                            <Text style={[styles.mapResultPinText, selected && styles.mapResultPinTextSelected]}>{index + 1}</Text>
                          </Pressable>
                        );
                      })}
                      <View style={styles.mapCaption}>
                        <Text style={styles.mapCaptionTitle}>Approximate charger locations</Text>
                        <Text style={styles.mapCaptionCopy}>Schematic map · street coverage is not live</Text>
                      </View>
                    </View>
                    <Text style={styles.mapResultsHint}>Select a numbered marker to view its schedule, compatibility, and price. Use List for the full comparison.</Text>
                    {(() => {
                      const selected = results.items.find((item) => item.listingId === selectedMapListingId) ?? results.items[0];
                      return <ChargerCard charger={selected} stale={staleResults} requesting={requestingListing === selected.listingId}
                        requestDisabled={requestingListing !== null} onRequest={() => void requestBooking(selected.listingId)} />;
                    })()}
                  </>
                )}
                {results.hasMore && !staleResults && <Action label={searching ? 'Loading…' : `Load more (${results.items.length} of ${results.total})`}
                  onPress={() => void search(results.items.length, true)} disabled={searching} />}
              </>
            )}
          </View>
        )}

        <View style={styles.footer}>
          <Text style={styles.footerTitle}>Compatibility comes first</Text>
          <Text style={styles.footerCopy}>Only verified matches can become bookable. Unverified equipment stays under review.</Text>
        </View>
      </ScrollView>
      <PrimaryTabBar active="explore" />
    </SafeAreaView>
  );
}

function createIdempotencyKey(): string {
  return `mobile-${Date.now()}-${Math.random().toString(36).slice(2, 12)}`;
}

function compatibilityLabel(outcome: string, verified: boolean, reason: string): string {
  if (outcome === 'COMPATIBLE' && verified) return 'Verified compatible';
  if (outcome === 'INCOMPATIBLE') return 'Not compatible';
  if (reason === 'CHARGER_NOT_IDENTIFIED') return 'Charger not identified';
  return 'Compatibility not verified';
}

function Field(props: { label: string; value: string; onChangeText: (value: string) => void; placeholder: string; keyboardType?: 'decimal-pad' }) {
  const styles = useThemeStyles(baseStyles);
  return <View style={styles.field}><Text style={styles.fieldLabel}>{props.label}</Text><TextInput accessibilityLabel={props.label} value={props.value} onChangeText={props.onChangeText} placeholder={props.placeholder} keyboardType={props.keyboardType} style={styles.fieldInput} /></View>;
}

function Action(props: { label: string; onPress: () => void; disabled?: boolean }) {
  const styles = useThemeStyles(baseStyles);
  return <Pressable accessibilityRole="button" disabled={props.disabled} onPress={props.onPress} style={[styles.actionButton, props.disabled && styles.disabled]}><Text style={styles.actionButtonText}>{props.label}</Text></Pressable>;
}

function ChargerCard({ charger, stale, requesting, requestDisabled, onRequest }: {
  charger: ChargerSearchResponse['items'][number];
  stale: boolean;
  requesting: boolean;
  requestDisabled: boolean;
  onRequest: () => void;
}) {
  const styles = useThemeStyles(baseStyles);
  const [details, setDetails] = useState<ChargerListingDetails | null>(null);
  const [loadingDetails, setLoadingDetails] = useState(false);
  const [detailsMessage, setDetailsMessage] = useState('');
  async function toggleDetails() {
    if (details) { setDetails(null); setDetailsMessage(''); return; }
    setLoadingDetails(true);
    setDetailsMessage('');
    try {
      setDetails(await api.getListingDetails(charger.listingId));
    } catch (error) {
      setDetailsMessage(error instanceof ApiError ? error.message : 'Charger details are unavailable right now.');
    } finally {
      setLoadingDetails(false);
    }
  }
  return (
    <View style={styles.card}>
      <View style={styles.cardTop}>
        <View style={styles.chargerGlyph}><Text style={styles.glyphText}>⚡</Text></View>
        <View style={styles.cardTitleBlock}>
          <Text style={styles.cardTitle}>{charger.title}</Text>
          <Text style={styles.cardArea}>{charger.distanceKm.toFixed(1)} km away · approximate location</Text>
          <Text style={styles.cardArea}>{charger.reviewCount ? `★ ${charger.averageRating.toFixed(1)} · ${charger.reviewCount} driver review${charger.reviewCount === 1 ? '' : 's'}` : 'No driver reviews yet'}</Text>
        </View>
      </View>
      <View style={styles.cardDivider} />
      <Text style={styles.slotText}>{new Date(charger.availabilityStart).toLocaleString()} – {new Date(charger.availabilityEnd).toLocaleString()}</Text>
      <Text style={styles.spec}>Owner-confirmed schedule · posted {new Date(charger.ownerConfirmedAt).toLocaleString()} · live charger status unavailable</Text>
      <Text style={styles.spec}>{charger.minimumDurationMinutes}–{charger.maximumDurationMinutes} min sessions · {charger.durationStepMinutes} min steps</Text>
      <View style={styles.cardBottom}>
        <View style={[styles.badge, charger.compatibilityVerified ? styles.goodBadge : styles.reviewBadge]}>
          <Text style={[styles.badgeText, charger.compatibilityVerified ? styles.goodText : styles.reviewText]}>
            {compatibilityLabel(charger.compatibilityOutcome, charger.compatibilityVerified, charger.compatibilityReason)}
          </Text>
        </View>
        <Text style={styles.price}>₹{(charger.pricePerHourPaise / 100).toFixed(2)}<Text style={styles.priceUnit}> / hour</Text></Text>
      </View>
      <Action label={loadingDetails ? 'Loading charger details…' : details ? 'Hide charger details' : 'View charger details'}
        disabled={loadingDetails} onPress={() => void toggleDetails()} />
      {!!detailsMessage && <Text style={styles.locationHint}>{detailsMessage}</Text>}
      {details && <View style={styles.cardDivider}>
        <Text style={styles.spec}>{details.chargerModelId
          ? [details.manufacturerName, details.chargerModelName, details.hardwareRevision && `Revision ${details.hardwareRevision}`].filter(Boolean).join(' · ')
          : details.manualChargerDescription || 'Charger identification is under manual review.'}</Text>
        {!!details.connectors.length && <Text style={styles.spec}>Connectors: {details.connectors.map((item) => item.displayName).join(', ')}</Text>}
        {!!details.chargingStandards.length && <Text style={styles.spec}>Standards: {details.chargingStandards.map((item) => item.displayName).join(', ')}</Text>}
        {details.specifications.map((item) => <Text key={`${item.key}-${item.verificationStatus}`} style={styles.spec}>
          {item.key.replaceAll('_', ' ')}: {item.textValue ?? item.numericValue ?? 'Not specified'}{item.unit ? ` ${item.unit}` : ''} · {item.verificationStatus.toLowerCase()}
        </Text>)}
      </View>}
      {charger.bookable && !stale ? (
        <Action label={requesting ? 'Sending request…' : 'Request this charger'} disabled={requestDisabled} onPress={onRequest} />
      ) : <Text style={styles.locationHint}>Not requestable · {charger.compatibilityReason.replaceAll('_', ' ').toLowerCase()}{stale ? ' · refresh results first' : ''}</Text>}
    </View>
  );
}

const baseStyles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: '#f4f7f4' },
  page: { paddingHorizontal: 20, paddingTop: 10, paddingBottom: 28, maxWidth: 720, width: '100%', alignSelf: 'center' },
  topRow: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16 },
  brandLine: { flexDirection: 'row', alignItems: 'center', gap: 7, marginBottom: 8 },
  brandMark: { width: 23, height: 23, backgroundColor: GREEN, borderRadius: 8, alignItems: 'center', justifyContent: 'center' },
  brandGlyph: { color: '#fff', fontSize: 13, fontWeight: '800' },
  eyebrow: { color: GREEN, fontSize: 10, letterSpacing: 1.6, fontWeight: '800' },
  heading: { color: INK, fontSize: 27, fontWeight: '800', letterSpacing: -0.7 },
  subheading: { color: MUTED, fontSize: 12, marginTop: 4 },
  locationButton: { flexDirection: 'row', alignItems: 'center', gap: 7, backgroundColor: '#fff', borderColor: '#e4ebe6', borderWidth: 1, paddingHorizontal: 11, paddingVertical: 9, borderRadius: 20 },
  accountGlyph: { color: GREEN, fontSize: 11 },
  locationText: { color: INK, fontWeight: '700', fontSize: 12 },
  mapPreview: { height: 192, borderRadius: 22, overflow: 'hidden', position: 'relative', backgroundColor: '#e6eee5', borderWidth: 1, borderColor: '#dfe8df', marginBottom: 14 },
  resultsMap: { height: 300, borderRadius: 22, overflow: 'hidden', position: 'relative', backgroundColor: '#e6eee5', borderWidth: 1, borderColor: '#dfe8df', marginBottom: 8 },
  mapParkOne: { position: 'absolute', left: '7%', top: '20%', width: '25%', height: '32%', backgroundColor: '#d6e6d5', borderRadius: 22, transform: [{ rotate: '-12deg' }] },
  mapParkTwo: { position: 'absolute', right: '8%', top: '31%', width: '26%', height: '25%', backgroundColor: '#d9e8d7', borderRadius: 30, transform: [{ rotate: '14deg' }] },
  mapRoad: { position: 'absolute', backgroundColor: '#f7f7ef', borderColor: '#e2e6db', borderWidth: 1, borderRadius: 12 },
  mapRoadOne: { width: '130%', height: 18, top: '29%', left: '-10%', transform: [{ rotate: '13deg' }] },
  mapRoadTwo: { width: '130%', height: 15, top: '67%', left: '-15%', transform: [{ rotate: '-12deg' }] },
  mapRoadThree: { width: 14, height: '140%', left: '34%', top: '-20%', transform: [{ rotate: '17deg' }] },
  mapRoadFour: { width: 12, height: '140%', left: '72%', top: '-15%', transform: [{ rotate: '-20deg' }] },
  mapRoadFive: { width: '75%', height: 10, top: '49%', left: '13%', transform: [{ rotate: '3deg' }] },
  mapTopRow: { position: 'absolute', zIndex: 2, left: 13, right: 13, top: 13, flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' },
  mapTag: { paddingHorizontal: 10, paddingVertical: 6, borderRadius: 12, backgroundColor: 'rgba(255,255,255,0.9)' },
  mapTagText: { color: GREEN, fontSize: 9, letterSpacing: 1.1, fontWeight: '800' },
  mapLocate: { height: 36, width: 36, borderRadius: 12, alignItems: 'center', justifyContent: 'center', backgroundColor: '#fff', borderWidth: 1, borderColor: '#e3eae5' },
  mapLocateGlyph: { color: GREEN, fontSize: 24, lineHeight: 27 },
  mapCrosshair: { position: 'absolute', top: '43%', left: '50%', width: 28, height: 28, marginLeft: -14, marginTop: -14, borderRadius: 14, borderWidth: 1, borderColor: '#4f8a67', backgroundColor: 'rgba(255,255,255,0.72)', alignItems: 'center', justifyContent: 'center' },
  mapDot: { width: 8, height: 8, borderRadius: 4, backgroundColor: GREEN },
  mapRadius: { position: 'absolute', width: '74%', aspectRatio: 1, borderRadius: 300, borderWidth: 1, borderColor: '#71a689', backgroundColor: 'rgba(255,255,255,0.18)', left: '13%', top: '2%' },
  mapCenterDot: { position: 'absolute', left: '48%', top: '43%', width: 12, height: 12, borderRadius: 6, backgroundColor: '#15251f', borderWidth: 3, borderColor: '#fff' },
  mapResultPin: { position: 'absolute', zIndex: 2, width: 34, height: 34, borderRadius: 17, borderWidth: 2, borderColor: '#fff', alignItems: 'center', justifyContent: 'center', backgroundColor: GREEN, transform: [{ translateX: -17 }, { translateY: -17 }] },
  mapResultPinSelected: { backgroundColor: '#15251f', borderColor: '#c8e6d1', width: 40, height: 40, borderRadius: 20, transform: [{ translateX: -20 }, { translateY: -20 }] },
  mapResultPinText: { color: '#fff', fontSize: 12, fontWeight: '800' },
  mapResultPinTextSelected: { color: '#c8e6d1' },
  mapResultsHint: { color: MUTED, fontSize: 11, lineHeight: 16, marginTop: 3, marginBottom: 10 },
  mapCaption: { position: 'absolute', zIndex: 2, bottom: 10, left: 10, right: 10, padding: 10, borderRadius: 14, backgroundColor: 'rgba(255,255,255,0.94)' },
  mapCaptionTitle: { color: INK, fontSize: 12, fontWeight: '800' },
  mapCaptionCopy: { color: MUTED, fontSize: 10, marginTop: 3 },
  ownerLink: { alignSelf: 'flex-start', backgroundColor: PALE, borderRadius: 16, paddingHorizontal: 12, paddingVertical: 8, marginTop: -8, marginBottom: 14 },
  ownerLinkText: { color: GREEN, fontWeight: '700', fontSize: 12 },
  vehicleRow: { flexDirection: 'row', gap: 8, paddingVertical: 10 },
  vehicleChip: { minWidth: 160, padding: 11, borderRadius: 13, borderWidth: 1, borderColor: '#dfe7e1', backgroundColor: '#fff' },
  selectedChip: { backgroundColor: PALE, borderColor: GREEN },
  vehicleName: { color: INK, fontSize: 12, fontWeight: '800' },
  vehicleYear: { color: MUTED, fontSize: 10, marginTop: 4 },
  sectionHeader: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: 16, marginBottom: 8 },
  locateButton: { backgroundColor: PALE, borderRadius: 16, paddingHorizontal: 12, paddingVertical: 8, minWidth: 118, alignItems: 'center' },
  locateText: { color: GREEN, fontSize: 11, fontWeight: '800' },
  coordinateRow: { flexDirection: 'row', gap: 10 },
  field: { flex: 1, marginBottom: 11 },
  fieldLabel: { color: INK, fontSize: 11, fontWeight: '700', marginBottom: 5 },
  fieldInput: { backgroundColor: '#fff', borderWidth: 1, borderColor: '#dfe7e1', borderRadius: 10, color: INK, fontSize: 13, paddingHorizontal: 11, paddingVertical: 10 },
  locationHint: { color: MUTED, fontSize: 11, lineHeight: 16, marginTop: 5, marginBottom: 8 },
  results: { marginTop: 24 },
  freshness: { color: GREEN, backgroundColor: PALE, borderRadius: 9, padding: 9, fontSize: 11, lineHeight: 16, marginTop: 3, marginBottom: 8 },
  staleFreshness: { color: '#8c4b17', backgroundColor: '#fff7e8' },
  message: { color: '#9a4d18', backgroundColor: '#fff7e8', padding: 11, borderRadius: 10, lineHeight: 17, fontSize: 12, marginTop: 12 },
  actionButton: { backgroundColor: GREEN, borderRadius: 12, alignItems: 'center', paddingVertical: 13, paddingHorizontal: 14, marginTop: 10 },
  actionButtonText: { color: '#fff', fontSize: 13, fontWeight: '800' },
  disabled: { opacity: 0.55 },
  slotText: { color: INK, fontSize: 12, fontWeight: '700', lineHeight: 18 },
  demoNotice: { flexDirection: 'row', alignItems: 'center', gap: 9, backgroundColor: '#fff7e8', borderColor: '#f1dfb9', borderWidth: 1, padding: 11, borderRadius: 12, marginBottom: 16 },
  noticeMark: { color: '#986b20', borderColor: '#d8bd86', borderWidth: 1, borderRadius: 9, width: 18, height: 18, textAlign: 'center', fontSize: 12, fontWeight: '700' },
  noticeText: { color: '#76541d', fontSize: 12, fontWeight: '600', flexShrink: 1 },
  searchBox: { height: 52, flexDirection: 'row', alignItems: 'center', backgroundColor: '#fff', borderRadius: 15, borderColor: '#e3eae5', borderWidth: 1, paddingHorizontal: 14, marginBottom: 20 },
  searchIcon: { color: GREEN, fontSize: 24, marginRight: 10 },
  searchInput: { flex: 1, color: INK, fontSize: 14 },
  filterHeader: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 23 },
  sectionTitle: { color: INK, fontSize: 17, fontWeight: '800' },
  radiusGroup: { flexDirection: 'row', gap: 8 },
  radiusChip: { borderWidth: 1, borderColor: '#dfe7e1', borderRadius: 18, paddingVertical: 7, paddingHorizontal: 12, backgroundColor: '#fff' },
  radiusChipSelected: { backgroundColor: PALE, borderColor: GREEN },
  radiusText: { color: MUTED, fontSize: 12, fontWeight: '700' },
  radiusTextSelected: { color: GREEN },
  customRadiusRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'flex-end', gap: 8, marginTop: -13, marginBottom: 20 },
  customRadiusLabel: { color: MUTED, fontSize: 11, fontWeight: '600' },
  customRadiusInput: { color: INK, fontSize: 12, fontWeight: '700', textAlign: 'center', borderWidth: 1, borderColor: '#dfe7e1', borderRadius: 10, backgroundColor: '#fff', minWidth: 52, paddingVertical: 6, paddingHorizontal: 8 },
  radiusError: { color: '#a23d38', fontSize: 11, textAlign: 'right', marginTop: -12, marginBottom: 18 },
  resultHeader: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 },
  resultsToggle: { flexDirection: 'row', backgroundColor: '#e8f0ea', borderRadius: 12, padding: 3, marginBottom: 12 },
  resultsToggleButton: { flex: 1, alignItems: 'center', justifyContent: 'center', minHeight: 38, borderRadius: 9 },
  resultsToggleSelected: { backgroundColor: '#fff', borderWidth: 1, borderColor: '#dfe7e1' },
  resultsToggleText: { color: MUTED, fontSize: 12, fontWeight: '700' },
  resultsToggleTextSelected: { color: GREEN },
  resultCaption: { color: MUTED, fontSize: 11, marginTop: 4 },
  resultCount: { color: GREEN, backgroundColor: PALE, borderRadius: 14, overflow: 'hidden', paddingHorizontal: 10, paddingVertical: 5, fontWeight: '800' },
  card: { backgroundColor: '#fff', borderColor: '#e7ede8', borderWidth: 1, borderRadius: 18, padding: 15, marginBottom: 12 },
  cardTop: { flexDirection: 'row', alignItems: 'center' },
  chargerGlyph: { width: 42, height: 42, alignItems: 'center', justifyContent: 'center', borderRadius: 13, backgroundColor: PALE, marginRight: 11 },
  glyphText: { color: GREEN, fontSize: 20 },
  cardTitleBlock: { flex: 1 },
  cardTitle: { color: INK, fontSize: 14, fontWeight: '800' },
  cardArea: { color: MUTED, fontSize: 11, marginTop: 4 },
  chevron: { color: '#8d9a92', fontSize: 21 },
  cardDivider: { height: 1, backgroundColor: '#edf1ee', marginVertical: 13 },
  specRow: { flexDirection: 'row', alignItems: 'center', gap: 7, marginBottom: 12 },
  spec: { color: '#47564d', fontSize: 12, fontWeight: '600' },
  specDot: { color: '#a2ada5' },
  cardBottom: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
  badge: { borderRadius: 12, paddingVertical: 5, paddingHorizontal: 8 },
  goodBadge: { backgroundColor: '#e8f4ed' },
  reviewBadge: { backgroundColor: '#fff2df' },
  badgeText: { fontSize: 10, fontWeight: '800' },
  goodText: { color: '#286d4c' },
  reviewText: { color: '#93651b' },
  availability: { color: '#28764f', fontSize: 10, fontWeight: '700' },
  unavailable: { color: '#8b8170' },
  priceRow: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', marginTop: 14 },
  price: { color: INK, fontSize: 18, fontWeight: '800' },
  priceUnit: { color: MUTED, fontSize: 11, fontWeight: '500' },
  detailsLink: { color: GREEN, fontSize: 12, fontWeight: '800' },
  emptyState: { backgroundColor: '#fff', borderRadius: 16, padding: 24, alignItems: 'center', borderWidth: 1, borderColor: '#e7ede8' },
  emptyTitle: { color: INK, fontWeight: '800', fontSize: 15 },
  emptyCopy: { color: MUTED, marginTop: 6, fontSize: 12 },
  footer: { marginTop: 10, padding: 15, borderRadius: 15, backgroundColor: '#edf4ef' },
  footerTitle: { color: INK, fontWeight: '800', fontSize: 13 },
  footerCopy: { color: MUTED, fontSize: 11, lineHeight: 16, marginTop: 5 },
});
