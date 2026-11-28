import Constants from 'expo-constants';
import { Platform } from 'react-native';
import { resolveDevelopmentMockPayments } from './apiModes';
import { resolveApiBaseUrl } from './apiBaseUrl';
import { clearSessionToken, readSessionCredentials, saveSessionCredentials, type SessionCredentials } from '@/services/session';

export type Page<T> = {
  items: T[];
  offset: number;
  limit: number;
  total: number;
  hasMore: boolean;
};

export type OtpChallenge = {
  challengeId: string;
  expiresAt: string;
  developmentCode: string | null;
  notice: string;
};

export type Profile = {
  id: string;
  phoneE164: string;
  displayName: string | null;
  phoneVerifiedAt: string | null;
  roles: string[];
};

export type ListingReviewItem = {
  id: string;
  ownerUserId: string;
  chargerModelId: string | null;
  manualChargerDescription: string | null;
  title: string;
  physicalChargerConfirmed: boolean;
  safetyRequirementsAcknowledged: boolean;
  approximateLatitude: number;
  approximateLongitude: number;
  pricePerHourPaise: number;
  createdAt: string;
  manufacturerName: string | null;
  chargerModelName: string | null;
  hardwareRevision: string | null;
};

export type Session = SessionCredentials & {
  tokenType: 'Bearer';
  profile: Profile;
};

export type GarageVehicle = {
  id: string;
  vehicleModelYearId: string | null;
  modelYear: number | null;
  catalogueStatus: string;
  manufacturer: string;
  model: string;
  variant: string | null;
  label: string | null;
  createdAt: string;
  vehicleCategory: 'TWO_WHEELER' | 'THREE_WHEELER' | 'FOUR_WHEELER' | null;
  chargerConnectorType: string | null;
  maximumAcChargingKw: number | null;
  maximumDcChargingKw: number | null;
  chargingNotes: string | null;
};
export type ManualVehicleInput = {
  manufacturer: string;
  model: string;
  vehicleCategory: 'TWO_WHEELER' | 'THREE_WHEELER' | 'FOUR_WHEELER';
  chargerConnectorType: string;
  maximumAcChargingKw: number | null;
  maximumDcChargingKw: number | null;
  chargingNotes: string | null;
};

export type Manufacturer = { id: string; slug: string; displayName: string };
export type ChargerModel = {
  id: string;
  manufacturerId: string;
  manufacturerName: string;
  slug: string;
  displayName: string;
  hardwareRevision: string | null;
  catalogueStatus: string;
};
export type VehicleModel = {
  id: string;
  manufacturerId: string;
  manufacturerName: string;
  slug: string;
  displayName: string;
  category: 'TWO_WHEELER' | 'THREE_WHEELER' | 'FOUR_WHEELER';
};
export type VehicleVariant = { id: string; modelId: string; slug: string; displayName: string };
export type VehicleModelYear = {
  id: string;
  variantId: string;
  modelYear: number;
  catalogueStatus: string;
};

export type ChargerListing = {
  id: string;
  chargerModelId: string | null;
  manualChargerDescription: string | null;
  title: string;
  verificationStatus: string;
  listingStatus: string;
  pricePerHourPaise: number;
  approximateLatitude: number;
  approximateLongitude: number;
  createdAt: string;
};
export type OwnerListingDetails = ChargerListing & {
  latitude: number | null;
  longitude: number | null;
  privateAddress: string | null;
};
export type AvailabilityWindow = {
  id: string;
  startAt: string;
  endAt: string;
  minimumDurationMinutes: number;
  maximumDurationMinutes: number;
  durationStepMinutes: number;
};
export type ChargerSearchMatch = {
  listingId: string;
  title: string;
  approximateLatitude: number;
  approximateLongitude: number;
  distanceKm: number;
  chargerModelId: string | null;
  pricePerHourPaise: number;
  availabilityStart: string;
  availabilityEnd: string;
  minimumDurationMinutes: number;
  maximumDurationMinutes: number;
  durationStepMinutes: number;
  ownerConfirmedAt: string;
  averageRating: number;
  reviewCount: number;
  compatibilityOutcome: string;
  compatibilityVerified: boolean;
  compatibilityReason: string;
  bookable: boolean;
};
export type ChargerSearchResponse = {
  latitude: number;
  longitude: number;
  radiusKm: number;
  vehicleModelYearId: string;
  startAt: string;
  endAt: string;
  bookingEnabled: boolean;
  offset: number;
  limit: number;
  total: number;
  hasMore: boolean;
  sort: ChargerSort;
  minimumPricePaise: number | null;
  maximumPricePaise: number | null;
  chargerModelId: string | null;
  availabilityNote: string;
  items: ChargerSearchMatch[];
};
export type ChargerSort = 'DISTANCE' | 'PRICE' | 'RATING' | 'AVAILABILITY';
export type ChargerListingDetails = ChargerListing & {
  connectors: { id: string; displayName: string; verificationStatus: string }[];
  chargingStandards: { id: string; displayName: string; verificationStatus: string }[];
  specifications: { key: string; textValue: string | null; numericValue: number | null; unit: string | null; verificationStatus: string }[];
  availability: AvailabilityWindow[];
  manufacturerName: string | null;
  chargerModelName: string | null;
  hardwareRevision: string | null;
  chargerCatalogueStatus: string | null;
};
export type Booking = {
  id: string;
  reference: string;
  listingId: string;
  listingTitle: string;
  startAt: string;
  endAt: string;
  status: string;
  quotedHourlyPricePaise: number;
  quotedTotalPaise: number;
  reservationExpiresAt: string;
  paymentDueAt: string | null;
  createdAt: string;
  accessAddress: string | null;
  driverArrived: boolean;
  ownerArrived: boolean;
  driverCompleted: boolean;
  ownerCompleted: boolean;
  driverReviewSubmitted: boolean;
};
export type BookingCreateResult = { booking: Booking; replayed: boolean };
export type BookingReview = { id: string; bookingId: string; listingId: string; rating: number; comment: string | null; createdAt: string };
export type SupportTicketSummary = {
  id: string; bookingId: string | null; category: string; subject: string; status: string;
  createdAt: string; updatedAt: string; resolvedAt: string | null;
};
export type SupportTicketDetail = {
  ticket: SupportTicketSummary;
  messages: { id: string; authorUserId: string | null; authorRole: string; message: string; createdAt: string }[];
  events: { id: string; actorUserId: string | null; actorRole: string; fromStatus: string | null; toStatus: string; note: string; createdAt: string }[];
};
export type Payment = {
  id: string;
  bookingId: string;
  provider: string;
  mode: string;
  providerPaymentReference: string;
  amountPaise: number;
  currency: string;
  status: string;
  checkoutLabel: string;
  createdAt: string;
  bookingStatus: string;
  replayed: boolean;
};
export type UserNotification = {
  id: string; eventType: string; title: string; message: string; bookingId: string | null;
  paymentAttemptId: string | null; createdAt: string; readAt: string | null;
};

const API_BASE_URL = resolveApiBaseUrl({
  configuredUrl: process.env.EXPO_PUBLIC_API_URL,
  configuredPort: process.env.EXPO_PUBLIC_API_PORT,
  hostUri: Platform.OS === 'web' ? null : Constants.expoConfig?.hostUri,
  platform: Platform.OS === 'web' ? 'web' : 'native',
  development: __DEV__,
});

export const mockPaymentsEnabled = resolveDevelopmentMockPayments(__DEV__, process.env.EXPO_PUBLIC_MOCK_PAYMENTS);

export class ApiError extends Error {
  constructor(message: string, readonly status: number) {
    super(message);
    this.name = 'ApiError';
  }
}

let refreshInFlight: Promise<SessionCredentials | null> | null = null;

async function request<T>(path: string, options: RequestInit = {}, token?: string): Promise<T> {
  if (!API_BASE_URL) {
    throw new ApiError('ChargeShare API URL is not configured for this build. Set EXPO_PUBLIC_API_URL.', 0);
  }

	let response = await sendRequest(path, options, token);
	if (response.status === 401 && token && path !== '/auth/refresh') {
		const credentials = await refreshAfterUnauthorized(token);
		if (credentials) {
			response = await sendRequest(path, options, credentials.accessToken);
			if (response.status === 401) await clearSessionToken();
		}
	}

  if (!response.ok) {
    let message = `ChargeShare request failed (${response.status}).`;
    try {
      const body: unknown = await response.json();
      if (typeof body === 'object' && body !== null && 'detail' in body && typeof body.detail === 'string') {
        message = body.detail;
      } else if (typeof body === 'object' && body !== null && 'message' in body && typeof body.message === 'string') {
        message = body.message;
      }
    } catch {
      // Keep a status-based message for empty or non-JSON errors.
    }
    throw new ApiError(message, response.status);
  }

  if (response.status === 204) return undefined as T;
  return (await response.json()) as T;
}

async function sendRequest(path: string, options: RequestInit, token?: string): Promise<Response> {
	try {
		return await fetch(`${API_BASE_URL}${path}`, {
			...options,
			headers: {
				Accept: 'application/json',
				...(options.body ? { 'Content-Type': 'application/json' } : {}),
				...(token ? { Authorization: `Bearer ${token}` } : {}),
				...options.headers,
			},
		});
	} catch {
		throw new ApiError(`Could not reach ChargeShare at ${API_BASE_URL}. Check the API URL and that the backend is running.`, 0);
	}
}

async function refreshAfterUnauthorized(usedToken: string): Promise<SessionCredentials | null> {
	if (refreshInFlight) return refreshInFlight;
	refreshInFlight = (async () => {
		const stored = await readSessionCredentials();
		if (!stored || !stored.refreshToken) {
			await clearSessionToken();
			return null;
		}
		if (stored.accessToken !== usedToken) return stored;
		const response = await sendRequest('/auth/refresh', {
			method: 'POST', body: JSON.stringify({ refreshToken: stored.refreshToken }),
		});
		if (!response.ok) {
			if (response.status === 401 || response.status === 403) await clearSessionToken();
			throw new ApiError(`Session refresh failed (${response.status}). Sign in again if the session has expired.`, response.status);
		}
		const refreshed: unknown = await response.json();
		if (!isSessionCredentials(refreshed)) {
			await clearSessionToken();
			throw new ApiError('The server returned an invalid refreshed session. Sign in again.', 500);
		}
		await saveSessionCredentials(refreshed);
		return refreshed;
	})();
	try {
		return await refreshInFlight;
	} finally {
		refreshInFlight = null;
	}
}

function isSessionCredentials(value: unknown): value is SessionCredentials {
	if (typeof value !== 'object' || value === null) return false;
	const credentials = value as Record<string, unknown>;
	return typeof credentials.accessToken === 'string' && typeof credentials.refreshToken === 'string' &&
		typeof credentials.expiresAt === 'string' && typeof credentials.refreshExpiresAt === 'string';
}

function requireDevelopmentMockPayments(): void {
	if (!mockPaymentsEnabled) {
		throw new ApiError('Mock payments are disabled. Enable EXPO_PUBLIC_MOCK_PAYMENTS=true in a development build to use the simulator.', 0);
	}
}

export const api = {
  startOtp: (phoneE164: string) => request<OtpChallenge>('/auth/otp/challenges', {
    method: 'POST',
    body: JSON.stringify({ phoneE164 }),
  }),
  verifyOtp: (challengeId: string, code: string) => request<Session>('/auth/otp/sessions', {
    method: 'POST',
    body: JSON.stringify({ challengeId, code }),
  }),
  getProfile: (token: string) => request<Profile>('/me', {}, token),
  updateProfile: (token: string, displayName: string) => request<Profile>('/me', {
    method: 'PUT',
    body: JSON.stringify({ displayName }),
  }, token),
  logout: (token: string) => request<void>('/me/sessions/revoke-current', { method: 'POST' }, token),
  deleteAccount: (token: string) => request<void>('/me/account', { method: 'DELETE' }, token),
  getListingReviewQueue: (token: string) => request<ListingReviewItem[]>('/admin/listings/review-queue', {}, token),
  reviewListing: (token: string, listingId: string, decision: 'APPROVE' | 'REJECT', reviewNote: string) =>
    request<{ reviewEventId: string; listingId: string; verificationStatus: string; listingStatus: string; reviewedAt: string }>(
      `/admin/listings/${encodeURIComponent(listingId)}/review`,
      { method: 'POST', body: JSON.stringify({ decision, reviewNote }) }, token,
    ),
  getVehicles: (token: string) => request<GarageVehicle[]>('/me/vehicles', {}, token),
  addVehicle: (token: string, vehicleModelYearId: string) => request<GarageVehicle>('/me/vehicles', {
    method: 'POST',
    body: JSON.stringify({ vehicleModelYearId }),
  }, token),
  addManualVehicle: (token: string, vehicle: ManualVehicleInput) => request<GarageVehicle>('/me/vehicles/manual', {
    method: 'POST', body: JSON.stringify(vehicle),
  }, token),
  removeVehicle: (token: string, vehicleId: string) => request<void>(`/me/vehicles/${encodeURIComponent(vehicleId)}`, {
    method: 'DELETE',
  }, token),
  getVehicleManufacturers: () => request<Page<Manufacturer>>('/catalogue/vehicle-manufacturers'),
  getVehicleModels: (manufacturerId: string) => request<Page<VehicleModel>>(
    `/catalogue/vehicle-models?manufacturerId=${encodeURIComponent(manufacturerId)}`,
  ),
  getVehicleVariants: (modelId: string) => request<Page<VehicleVariant>>(
    `/catalogue/vehicle-variants?modelId=${encodeURIComponent(modelId)}`,
  ),
  getVehicleModelYears: (variantId: string) => request<Page<VehicleModelYear>>(
    `/catalogue/vehicle-model-years?variantId=${encodeURIComponent(variantId)}`,
  ),
  getChargerManufacturers: () => request<Page<Manufacturer>>('/catalogue/charger-manufacturers'),
  getChargerModels: (manufacturerId: string) => request<Page<ChargerModel>>(
    `/catalogue/charger-models?manufacturerId=${encodeURIComponent(manufacturerId)}`,
  ),
  getMyListings: (token: string) => request<ChargerListing[]>('/me/listings', {}, token),
  getMyListingDetails: (token: string, listingId: string) => request<OwnerListingDetails>(
    `/me/listings/${encodeURIComponent(listingId)}`, {}, token,
  ),
  createListing: (token: string, listing: {
    title: string; chargerModelId: string | null; manualChargerDescription: string | null; latitude: number; longitude: number;
    privateAddress: string; pricePerHourPaise: number; physicalChargerConfirmed: boolean;
    safetyRequirementsAcknowledged: boolean;
  }) => request<ChargerListing>('/me/listings', { method: 'POST', body: JSON.stringify(listing) }, token),
  pauseListing: (token: string, listingId: string) => request<ChargerListing>(
    `/me/listings/${encodeURIComponent(listingId)}/pause`, { method: 'PUT' }, token,
  ),
  activateListing: (token: string, listingId: string) => request<ChargerListing>(
    `/me/listings/${encodeURIComponent(listingId)}/activate`, { method: 'PUT' }, token,
  ),
  getAvailability: (token: string, listingId: string) => request<AvailabilityWindow[]>(
    `/me/listings/${encodeURIComponent(listingId)}/availability`, {}, token,
  ),
  addAvailability: (token: string, listingId: string, startAt: string, endAt: string) => request<AvailabilityWindow>(
    `/me/listings/${encodeURIComponent(listingId)}/availability`, {
      method: 'POST', body: JSON.stringify({ startAt, endAt, minimumDurationMinutes: 30, maximumDurationMinutes: 240, durationStepMinutes: 30 }),
    }, token,
  ),
  updateListing: (token: string, listingId: string, listing: {
    title: string; chargerModelId: string | null; manualChargerDescription: string | null; latitude: number; longitude: number;
    privateAddress: string; pricePerHourPaise: number; physicalChargerConfirmed: boolean;
    safetyRequirementsAcknowledged: boolean;
  }) => request<ChargerListing>(`/me/listings/${encodeURIComponent(listingId)}`, { method: 'PUT', body: JSON.stringify(listing) }, token),
  getListingDetails: (listingId: string) => request<ChargerListingDetails>(`/listings/${encodeURIComponent(listingId)}`),
  removeAvailability: (token: string, listingId: string, availabilityId: string) => request<void>(
    `/me/listings/${encodeURIComponent(listingId)}/availability/${encodeURIComponent(availabilityId)}`, { method: 'DELETE' }, token,
  ),
  searchChargers: (search: {
    latitude: number; longitude: number; radiusKm: number; vehicleModelYearId: string; startAt: string; endAt: string;
    limit?: number; offset?: number; sort?: ChargerSort; minimumPricePaise?: number; maximumPricePaise?: number; chargerModelId?: string;
  }) => {
    const params = new URLSearchParams({
      latitude: String(search.latitude), longitude: String(search.longitude), radiusKm: String(search.radiusKm),
      vehicleModelYearId: search.vehicleModelYearId, startAt: search.startAt, endAt: search.endAt,
    });
    params.set('limit', String(search.limit ?? 20));
    params.set('offset', String(search.offset ?? 0));
    params.set('sort', search.sort ?? 'DISTANCE');
    if (search.minimumPricePaise !== undefined) params.set('minimumPricePaise', String(search.minimumPricePaise));
    if (search.maximumPricePaise !== undefined) params.set('maximumPricePaise', String(search.maximumPricePaise));
    if (search.chargerModelId) params.set('chargerModelId', search.chargerModelId);
    return request<ChargerSearchResponse>(`/discovery/chargers?${params.toString()}`);
  },
  createBooking: (token: string, idempotencyKey: string, booking: {
    listingId: string; userVehicleId: string; startAt: string; endAt: string;
  }) => request<BookingCreateResult>('/me/bookings', {
    method: 'POST', headers: { 'Idempotency-Key': idempotencyKey }, body: JSON.stringify(booking),
  }, token),
  getBookings: (token: string) => request<Booking[]>('/me/bookings', {}, token),
  cancelBooking: (token: string, bookingId: string) => request<Booking>(
    `/me/bookings/${encodeURIComponent(bookingId)}/cancel`, { method: 'POST' }, token,
  ),
  confirmBookingSession: (token: string, bookingId: string, action: 'ARRIVE' | 'START' | 'COMPLETE') => request<Booking>(
    `/me/bookings/${encodeURIComponent(bookingId)}/session-confirmations`, {
      method: 'POST', body: JSON.stringify({ action }),
    }, token,
  ),
  reviewBooking: (token: string, bookingId: string, rating: number, comment: string) => request<BookingReview>(
    `/me/bookings/${encodeURIComponent(bookingId)}/review`, {
      method: 'POST', body: JSON.stringify({ rating, comment }),
    }, token,
  ),
  getSupportTickets: (token: string) => request<SupportTicketSummary[]>('/me/support-tickets', {}, token),
  getSupportTicket: (token: string, ticketId: string) => request<SupportTicketDetail>(`/me/support-tickets/${encodeURIComponent(ticketId)}`, {}, token),
  createSupportTicket: (token: string, ticket: { bookingId?: string; category: string; subject: string; message: string }) => request<SupportTicketDetail>(
    '/me/support-tickets', { method: 'POST', body: JSON.stringify(ticket) }, token,
  ),
  replyToSupportTicket: (token: string, ticketId: string, message: string) => request<SupportTicketDetail>(
    `/me/support-tickets/${encodeURIComponent(ticketId)}/messages`, { method: 'POST', body: JSON.stringify({ message }) }, token,
  ),
  getOwnerBookings: (token: string) => request<Booking[]>('/me/owner-bookings', {}, token),
  decideOwnerBooking: (token: string, bookingId: string, decision: 'ACCEPT' | 'REJECT') => request<Booking>(
    `/me/owner-bookings/${encodeURIComponent(bookingId)}/decision`, {
      method: 'PUT', body: JSON.stringify({ decision, note: decision === 'ACCEPT' ? 'Accepted by charger owner' : 'Declined by charger owner' }),
    }, token,
  ),
  initiateMockPayment: (token: string, bookingId: string, idempotencyKey: string) => request<Payment>(
    mockPaymentRequestPath(`/me/bookings/${encodeURIComponent(bookingId)}/payments`), {
      method: 'POST', headers: { 'Idempotency-Key': idempotencyKey },
    }, token,
  ),
  simulateMockPaymentSuccess: (token: string, paymentId: string) => request<Payment>(
    mockPaymentRequestPath(`/me/payments/${encodeURIComponent(paymentId)}/simulate-success`), { method: 'POST' }, token,
  ),
  getPaymentStatus: (token: string, paymentId: string) => request<Payment>(
    `/me/payments/${encodeURIComponent(paymentId)}`, {}, token,
  ),
  getNotifications: (token: string) => request<UserNotification[]>('/me/notifications', {}, token),
  markNotificationRead: (token: string, notificationId: string) => request<void>(
    `/me/notifications/${encodeURIComponent(notificationId)}/read`, { method: 'POST' }, token,
  ),
};

function mockPaymentRequestPath(path: string): string {
	requireDevelopmentMockPayments();
	return path;
}

