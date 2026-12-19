import { priceError, priceLimit } from './prices';
import { collectSize, dimensionsFrom, dimensionLabel, shiftDecimal } from './itemSize';
import { normalizeTelegram, validAnimalCount } from './contactFields';
import { dateError, lastDate, validDate } from '../components/DateInput';
import type { Account, Place, Publication, PublicationType } from '../types';
import { cargoVehicle } from '../components/Catalog';
import { bishkekDateTime, today } from '../components/ui';
import type { PlaceValue } from '../components/PlaceInput';

export interface PublicationDraft {
    createdId: string;
    from: PlaceValue;
    to: PlaceValue;
    area: PlaceValue;
    date: string;
    time: string;
    mode: string;
    availableFrom: string;
    availableUntil: string;
    priceNegotiable: boolean;
    parcelPriceNegotiable: boolean;
    priceUnit: string;
    price: string;
    conditions: string;
    offeredSeats: string;
    onePassenger: boolean;
    pricePerPassenger: string;
    parcelPrice: string;
    allowsParcels: boolean;
    allowsBaggage: boolean;
    allowsSmallCargo: boolean;
    allowsPickupAtAddress: boolean;
    pickupArea: string;
    comment: string;
    vehicleType: string;
    serviceCategory: string;
    cargoType: string;
    animalType: string;
    animalCount: string;
    weightKg: string;
    dimensions: string;
    lengthCm: string;
    widthCm: string;
    heightCm: string;
    sizeChanged: boolean;
    allowsPets: boolean;
    lengthM: string;
    widthM: string;
    heightM: string;
    budget: string;
    loaders: string;
    category: string;
    description: string;
    passengers: string;
    baggage: boolean;
    desiredPrice: string;
    contactMethod: string;
    telegramContact: string;
}
export const newDraft = (): PublicationDraft => ({
    createdId: '',
    from: { text: '', place: null },
    to: { text: '', place: null },
    area: { text: '', place: null },
    date: '',
    time: '',
    mode: 'ROUTE',
    availableFrom: '',
    availableUntil: '',
    priceNegotiable: false,
    parcelPriceNegotiable: false,
    priceUnit: 'PER_TRIP',
    price: '',
    conditions: '',
    offeredSeats: '1',
    onePassenger: false,
    pricePerPassenger: '',
    parcelPrice: '',
    allowsParcels: false,
    allowsBaggage: true,
    allowsSmallCargo: false,
    allowsPickupAtAddress: false,
    pickupArea: '',
    comment: '',
    vehicleType: '',
    serviceCategory: '',
    cargoType: '',
    animalType: '',
    animalCount: '1',
    weightKg: '',
    dimensions: '',
    lengthCm: '',
    widthCm: '',
    heightCm: '',
    sizeChanged: false,
    allowsPets: false,
    lengthM: '',
    widthM: '',
    heightM: '',
    budget: '',
    loaders: '0',
    category: '',
    description: '',
    passengers: '1',
    baggage: false,
    desiredPrice: '',
    contactMethod: '',
    telegramContact: '',
});
export function prefillDraft(
    type: PublicationType,
    params: URLSearchParams,
): Partial<PublicationDraft> | null {
    const result: Partial<PublicationDraft> = {};
    for (const name of ['from', 'to'] as const) {
        const label = params.get(`${name}Label`) || params.get(`${name}Name`);
        if (!label) continue;
        const key = params.get(`${name}Key`),
            lat = params.get(`${name}Lat`),
            lon = params.get(`${name}Lon`);
        const latitude = Number(lat),
            longitude = Number(lon);
        result[name] =
            key && lat && lon && Number.isFinite(latitude) && Number.isFinite(longitude)
                ? {
                      text: label,
                      place: {
                          label,
                          localityKey: key,
                          localityName: params.get(`${name}Name`) || label,
                          latitude,
                          longitude,
                      },
                  }
                : { text: label, place: null };
    }
    const seats = params.get('minSeats');
    if (type === 'ride' && seats && /^[1-8]$/.test(seats)) result.passengers = seats;
    const vehicle = params.get('vehicleType');
    if (['cargo', 'animals', 'ride', 'parcel'].includes(type) && vehicle && catalogCode.test(vehicle))
        result.vehicleType = vehicle;
    const serviceCategory = params.get('serviceCategory');
    if ((type === 'cargo' || type === 'animals') && serviceCategory && catalogCode.test(serviceCategory))
        result.serviceCategory = serviceCategory;
    if (type === 'trip' && params.get('mode') === 'parcelOrders') result.allowsParcels = true;
    const date = params.get('date');
    if (date && validDate(date) && date >= today() && date <= lastDate()) {
        if (type === 'free-transport') result.availableFrom = `${date}T09:00`;
        else result.date = date;
    }
    if (type === 'free-transport' && (result.from || result.to)) result.mode = 'ROUTE';
    return Object.keys(result).length ? result : null;
}
const placeValue = (place: Place | null | undefined) =>
    place ? { text: place.label, place } : { text: '', place: null };
const localDateTime = (value: string) => value.slice(0, 16);
const plain = (value: string | number | null | undefined) =>
    value == null || value === '' ? '' : shiftDecimal(String(value), 0) || String(value);
export function draftFromPublication(
    type: PublicationType,
    item: Publication,
    keepDates: boolean,
): Partial<PublicationDraft> {
    const result: Partial<PublicationDraft> = {
        contactMethod: item.contactMethod ?? '',
    };
    if ('mode' in item) {
        return {
            ...result,
            mode: item.mode,
            from: placeValue(item.from),
            to: placeValue(item.to),
            area: placeValue(item.area),
            availableFrom: keepDates ? localDateTime(item.availableFrom) : '',
            availableUntil: keepDates ? localDateTime(item.availableUntil) : '',
            priceNegotiable: item.priceUnit === 'NEGOTIABLE',
            priceUnit: item.priceUnit === 'NEGOTIABLE' ? 'PER_TRIP' : item.priceUnit,
            price: plain(item.price),
            conditions: item.conditions ?? '',
            allowsPets: item.allowsPets ?? false,
        };
    }
    Object.assign(result, { from: placeValue(item.from), to: placeValue(item.to) });
    if ('departureAt' in item && keepDates) {
        result.date = item.departureAt.slice(0, 10);
        result.time = item.departureAt.slice(11, 16);
    }
    if ('budget' in item) result.priceNegotiable = item.budget == null;
    if ('sender' in item) {
        return {
            ...result,
            date: keepDates ? item.date : '',
            time: keepDates ? item.time || '' : '',
            vehicleType: item.vehicleType ?? '',
            category: item.category,
            description: item.description,
            weightKg: plain(item.weightKg),
            dimensions: item.dimensions ?? '',
            ...dimensionsFrom(item),
            budget: plain(item.budget),
        };
    }
    if ('driver' in item)
        return {
            ...result,
            offeredSeats: String(item.offeredSeats),
            onePassenger: item.offeredSeats > 0,
            priceNegotiable: item.offeredSeats > 0 && item.pricePerPassenger == null,
            parcelPriceNegotiable: item.allowsParcels && item.parcelPrice == null,
            pricePerPassenger: plain(item.pricePerPassenger),
            parcelPrice: plain(item.parcelPrice),
            allowsParcels: item.allowsParcels,
            allowsBaggage: item.allowsBaggage,
            allowsSmallCargo: item.allowsSmallCargo,
            allowsPickupAtAddress: item.allowsPickupAtAddress,
            pickupArea: item.pickupArea ?? '',
            comment: item.comment ?? '',
        };
    if ('passenger' in item)
        return {
            ...result,
            vehicleType: item.vehicleType ?? '',
            passengers: String(item.passengers),
            baggage: item.baggage,
            priceNegotiable: item.desiredPrice == null,
            desiredPrice: plain(item.desiredPrice),
            comment: item.comment ?? '',
        };
    if (type === 'animals')
        return {
            ...result,
            animalType: item.animalType ?? '',
            animalCount: String(item.animalCount ?? 1),
            vehicleType: item.vehicleType,
            serviceCategory: item.serviceCategory ?? '',
            budget: plain(item.budget),
            comment: item.comment ?? '',
        };
    return {
        ...result,
        vehicleType: item.vehicleType,
        serviceCategory: item.serviceCategory ?? '',
        cargoType: item.cargoType,
        ...dimensionsFrom(item),
        lengthM: item.lengthM ?? '',
        widthM: item.widthM ?? '',
        heightM: item.heightM ?? '',
        weightKg: plain(item.weightKg),
        dimensions: item.dimensions ?? '',
        budget: plain(item.budget),
        loaders: String(item.loaders),
        comment: item.comment ?? '',
    };
}
export { cargoVehicle };
export const draftSeats = (draft: PublicationDraft, account?: Account | null) =>
    cargoVehicle(account?.vehicle?.type) ? (draft.onePassenger ? 1 : 0) : Number(draft.offeredSeats);
const catalogCode = /^[A-Z][A-Z0-9_]{1,29}$/;
export const sizeLabel = dimensionLabel;
export function sameRoutePoint(from: Place | null | undefined, to: Place | null | undefined) {
    if (from?.latitude == null || from.longitude == null || to?.latitude == null || to.longitude == null)
        return false;
    const radians = (value: number) => (value * Math.PI) / 180;
    const latitude = radians(to.latitude - from.latitude);
    const longitude = radians(to.longitude - from.longitude);
    const a =
        Math.sin(latitude / 2) ** 2 +
        Math.cos(radians(from.latitude)) * Math.cos(radians(to.latitude)) * Math.sin(longitude / 2) ** 2;
    return 2 * 6371000 * Math.asin(Math.sqrt(a)) < 50;
}

export function collectPublication(
    type: PublicationType,
    draft: PublicationDraft,
    account: Account,
    options: { editing?: boolean; maxPassengers?: number } = {},
) {
    const errors: Record<string, string> = {};
    const body: Record<string, unknown> = {};
    const point = (name: 'from' | 'to' | 'area'): Place | null => {
        const value = draft[name];
        if (!value.text.trim()) errors[name] = 'required';
        else if (!value.place) errors[name] = 'choose_place';
        return value.place;
    };
    const amount = (name: 'price' | 'pricePerPassenger' | 'parcelPrice' | 'budget' | 'desiredPrice') => {
        const flag = name === 'parcelPrice' ? 'parcelPriceNegotiable' : 'priceNegotiable';
        if (draft[flag]) {
            body[flag] = true;
            return;
        }
        const value = (draft[name] ?? '').trim();
        const problem = priceError(value, priceLimit(type));
        if (problem) errors[name] = problem;
        else body[name] = value;
    };
    const text = (
        name: 'conditions' | 'description' | 'comment' | 'dimensions' | 'cargoType' | 'pickupArea',
        max = 1000,
        required = false,
    ) => {
        const value = draft[name].trim();
        if (required && !value) errors[name] = 'required';
        if (value.length > max) errors[name] = name === 'conditions' ? 'invalid_length' : 'too_long';
        return value || null;
    };
    if (type === 'free-transport') {
        body.mode = draft.mode;
        body.from = draft.mode === 'AREA' ? null : point('from');
        body.to = draft.mode === 'AREA' ? null : point('to');
        body.area = draft.mode === 'AREA' ? point('area') : null;
        if (draft.mode !== 'AREA' && sameRoutePoint(draft.from.place, draft.to.place))
            errors.to = 'same_as_from';
        body.availableFrom = bishkekDateTime(draft.availableFrom);
        body.availableUntil = bishkekDateTime(draft.availableUntil);
        const start = Date.parse(String(body.availableFrom)),
            end = Date.parse(String(body.availableUntil));
        const startProblem = dateError(draft.availableFrom.split('T')[0], true);
        const endProblem = dateError(draft.availableUntil.split('T')[0], true);
        if (startProblem || !Number.isFinite(start)) errors.availableFrom = startProblem || 'invalid';
        if (endProblem || !Number.isFinite(end)) errors.availableUntil = endProblem || 'invalid';
        else if (end <= Date.now()) errors.availableUntil = 'must_be_future';
        else if (end <= start) errors.availableUntil = 'period_order';
        body.priceUnit = draft.priceNegotiable ? 'NEGOTIABLE' : draft.priceUnit;
        if (body.priceUnit !== 'NEGOTIABLE') amount('price');
        body.conditions = text('conditions');
        body.allowsPets = draft.allowsPets;
    } else {
        body.from = point('from');
        body.to = point('to');
        if (sameRoutePoint(draft.from.place, draft.to.place)) errors.to = 'same_as_from';
        const dateProblem = dateError(draft.date, true, today());
        if (dateProblem) errors.date = dateProblem;
        if (type === 'parcel') {
            body.date = draft.date;
            body.time = draft.time || null;
            if (draft.time) {
                if (!/^([01]\d|2[0-3]):[0-5]\d$/.test(draft.time)) errors.time = 'invalid';
                else if (Date.parse(`${draft.date}T${draft.time}:00+06:00`) <= Date.now())
                    errors.time = 'must_be_future';
            }
        } else {
            body.departureAt = draft.date && draft.time ? `${draft.date}T${draft.time}:00+06:00` : '';
            if (!draft.time) errors.time = 'required';
            else if (Date.parse(String(body.departureAt)) <= Date.now()) errors.time = 'must_be_future';
            body.comment = text('comment');
        }
        if (type === 'trip') {
            const cargo = cargoVehicle(account.vehicle?.type);
            const seats = draftSeats(draft, account);
            const seatsField = cargo ? 'onePassenger' : 'offeredSeats';
            const capacity = account.vehicle?.passengerCapacity ?? 0;
            if (cargo) {
                if (seats > capacity) errors.onePassenger = 'passenger_capacity';
            } else if (!draft.offeredSeats || !Number.isInteger(seats) || seats < 0 || seats > capacity)
                errors.offeredSeats = 'out_of_range';
            if (seats === 0 && !draft.allowsParcels) errors[seatsField] = 'trip_needs_capability';
            if (seats > 0) amount('pricePerPassenger');
            if (draft.allowsParcels) amount('parcelPrice');
            Object.assign(body, {
                offeredSeats: seats,
                allowsParcels: draft.allowsParcels,
                allowsBaggage: draft.allowsBaggage,
                allowsSmallCargo: draft.allowsParcels && draft.allowsSmallCargo,
                allowsPickupAtAddress: draft.allowsPickupAtAddress,
                pickupArea: draft.allowsPickupAtAddress ? text('pickupArea', 200) : null,
            });
        } else if (type === 'animals') {
            amount('budget');
            if (!/^[A-Z][A-Z0-9_]{1,29}$/.test(draft.animalType)) errors.animalType = 'required';
            if (!validAnimalCount(draft.animalCount)) errors.animalCount = 'out_of_range';
            if (!catalogCode.test(draft.vehicleType)) errors.vehicleType = 'required';
            Object.assign(body, {
                serviceCategory: draft.serviceCategory || null,
                animalType: draft.animalType,
                animalCount: Number(draft.animalCount),
                vehicleType: draft.vehicleType,
            });
        } else if (type === 'cargo' || type === 'parcel') {
            amount('budget');
            if (!/^\d{1,9}(\.\d{1,3})?$/.test(draft.weightKg) || Number(draft.weightKg) <= 0)
                errors.weightKg = 'parcel_weight';
            Object.assign(body, {
                weightKg: draft.weightKg,
            });
            if (type === 'cargo') {
                if (!catalogCode.test(draft.vehicleType)) errors.vehicleType = 'required';
                Object.assign(body, {
                    serviceCategory: draft.serviceCategory || null,
                    vehicleType: draft.vehicleType,
                    cargoType: text('cargoType', 200, true),
                    loaders: Number(draft.loaders) > 0 ? 1 : 0,
                });
            } else {
                if (!draft.category) errors.category = 'required';
                Object.assign(body, {
                    category: draft.category,
                    description: text('description', 1000, true),
                });
            }
        } else {
            amount('desiredPrice');
            const passengers = Number(draft.passengers);
            if (!Number.isInteger(passengers) || passengers < 1 || passengers > (options.maxPassengers ?? 8))
                errors.passengers = 'out_of_range';
            Object.assign(body, {
                passengers,
                baggage: draft.baggage,
            });
        }
    }
    if (type === 'cargo' || type === 'parcel') {
        const collected = collectSize(draft, type === 'cargo', draft.sizeChanged ? '' : draft.dimensions);
        Object.assign(errors, collected.errors);
        if (!options.editing || draft.sizeChanged) {
            body.size = collected.size;
            body.sizeChanged = draft.sizeChanged;
            if (!collected.size && draft.dimensions && !draft.sizeChanged) body.dimensions = draft.dimensions;
        }
    }
    if (type === 'ride' || type === 'parcel') {
        if (draft.vehicleType && !catalogCode.test(draft.vehicleType)) errors.vehicleType = 'invalid';
        body.vehicleType = draft.vehicleType || null;
    }
    if (!['CALL', 'WHATSAPP', 'TELEGRAM'].includes(draft.contactMethod)) errors.contactMethod = 'required';
    if (draft.contactMethod === 'TELEGRAM') {
        const contact = normalizeTelegram(draft.telegramContact);
        if (!contact) errors.telegramContact = 'invalid';
        else body.telegramContact = contact;
    }
    body.contactMethod = draft.contactMethod;
    return { body, errors };
}
