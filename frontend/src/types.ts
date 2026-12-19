export interface ItemSize {
    lengthCm: string;
    widthCm: string;
    heightCm: string;
}
export type Language = 'ru' | 'ky' | 'en';
export type Role = 'client' | 'driver';
export type Layout = 'auto' | 'mobile' | 'desktop';
export type VehicleType = string;
export type BodyType = 'OPEN' | 'CLOSED' | 'TENT' | 'REFRIGERATED' | 'OTHER';
export interface Person {
    id: string;
    name: string;
}
export type PlaceType =
    'CITY' | 'VILLAGE' | 'AIRPORT' | 'STATION' | 'BUS_STATION' | 'BORDER_CROSSING' | 'DISTRICT' | 'PLACE';
export interface Place {
    label: string;
    localityKey: string;
    localityName: string;
    latitude?: number;
    longitude?: number;
    name?: string;
    type?: PlaceType;
    area?: string;
}
export interface Vehicle {
    id: string;
    type: VehicleType;
    brand: string;
    model: string;
    color: string;
    passengerCapacity: number;
    loadCapacityKg: string | number | null;
    bodyType: BodyType | null;
    licensePlate?: string;
    supportsAnimalTransport?: boolean;
}
export interface Restriction {
    type: 'ACTIONS' | 'LOGIN';
    reason: string;
    endsAt: string | null;
    permanent: boolean;
}
export interface Account extends Person {
    email: string;
    phone: string | null;
    language: Language;
    roles: string[];
    vehicle: Vehicle | null;
    restriction?: Restriction | null;
    vehicleRestriction?: { reason: string; restrictedAt: string } | null;
}
export interface Page<T> {
    items: T[];
    page: number;
    size: number;
    totalElements: number;
}
export interface FreeTransport {
    allowsPets?: boolean;
    contactMethod?: ContactMethod | null;
    id: string;
    publicId: string;
    driver: Person;
    vehicle: Vehicle;
    mode: 'ROUTE' | 'AREA';
    from: Place | null;
    to: Place | null;
    area: Place | null;
    availableFrom: string;
    availableUntil: string;
    conditions: string | null;
    priceUnit: 'PER_TRIP' | 'PER_HOUR' | 'NEGOTIABLE';
    price: string | null;
    status: 'OPEN' | 'BOOKED' | 'WITHDRAWN' | 'COMPLETED';
    active: boolean;
    createdAt: string;
    updatedAt: string;
}
export interface FreeTransportRequest {
    size?: ItemSize | null;
    id: string;
    publicId: string;
    freeTransportId: string;
    client: Person;
    date: string;
    description: string;
    comment: string | null;
    status: 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'CANCELLED' | 'COMPLETED' | 'CLOSED';
    createdAt: string;
    updatedAt: string;
    agreedPrice?: string | number | null;
    departed?: boolean;
}
export type AnimalRecipientType = 'SENDER' | 'OTHER';
export interface AnimalRecipient {
    type: AnimalRecipientType | null;
    name: string | null;
    phone: string | null;
    handoverComment: string | null;
    editable: boolean;
}
export type ContactMethod = 'CALL' | 'WHATSAPP' | 'TELEGRAM';

type ParticipantContact = Person & { phone: string; telegramContact?: string; contactMethod?: ContactMethod };

export interface Contacts {
    client: ParticipantContact;
    driver: ParticipantContact;
    licensePlate: string;
    recipient?: AnimalRecipient;
}
export interface Review {
    id: string;
    author: Person;
    rating: number;
    text: string;
    createdAt: string;
}
export interface PublicProfile extends Person {
    registeredAt: string;
    vehicle: Pick<Vehicle, 'type' | 'brand'> | null;
    completedTransports: number;
    rating: number | null;
    reviewsCount: number;
}
export interface TimedRoute {
    contactMethod?: ContactMethod | null;
    id: string;
    publicId: string;
    from: Place;
    to: Place;
    departureAt: string;
    status: string;
    createdAt: string;
    updatedAt: string;
}
export interface Trip extends TimedRoute {
    driver: Person;
    vehicle: Vehicle;
    offeredSeats: number;
    availableSeats: number;
    pricePerPassenger: string | null;
    parcelPrice?: string | null;
    allowsParcels: boolean;
    allowsBaggage: boolean;
    allowsPickupAtAddress: boolean;
    pickupArea: string | null;
    allowsSmallCargo: boolean;
    comment: string | null;
    acceptingRequests: boolean;
}
export interface Cargo extends TimedRoute {
    requestType?: 'CARGO' | 'ANIMALS';
    animalType?: string;
    animalCount?: number;
    client: Person;
    vehicleType: VehicleType;
    serviceCategory?: string | null;
    cargoType: string;
    weightKg: string;
    dimensions: string | null;
    lengthM?: string | null;
    widthM?: string | null;
    heightM?: string | null;
    budget: string | null;
    comment: string | null;
    loaders: number;
    acceptingOffers: boolean;
}
export interface Parcel {
    size?: ItemSize | null;
    vehicleType?: VehicleType | null;
    contactMethod?: ContactMethod | null;
    id: string;
    publicId: string;
    sender: Person;
    from: Place;
    to: Place;
    category: string;
    description: string;
    weightKg: string;
    dimensions: string | null;
    date: string;
    time?: string | null;
    budget: string | null;
    status: string;
    active: boolean;
    createdAt: string;
    updatedAt: string;
}
export interface Ride extends TimedRoute {
    vehicleType?: VehicleType | null;
    passenger: Person;
    passengers: number;
    baggage: boolean;
    desiredPrice: string | null;
    comment: string | null;
    contactMethod: ContactMethod;
    active: boolean;
}
export type PublicationType = 'trip' | 'cargo' | 'animals' | 'parcel' | 'ride' | 'free-transport';
export type Publication = Trip | Cargo | Parcel | Ride | FreeTransport;
export interface Offer {
    id: string;
    cargoRequestId?: string;
    parcelOrderId?: string;
    rideRequestId?: string;
    driver: Person;
    vehicle: Vehicle;
    price: string;
    comment: string | null;
    pickupAt?: string;
    status: string;
    createdAt: string;
    updatedAt: string;
    canReview?: boolean;
    myReview?: Review | null;
}
export interface TripRequest {
    size?: ItemSize | null;
    id: string;
    publicId: string;
    tripId: string;
    passenger?: Person;
    sender?: Person;
    status: string;
    agreedPrice?: string | null;
    price?: string;
    description?: string;
    createdAt: string;
    updatedAt: string;
    canReview: boolean;
    myReview: Review | null;
}
