import { ApiError } from '../api.js';
import {
    DEMO_PASSWORD, demoPlaces, demoUsers, demoTrips, demoCargoRequests,
    demoPassengerRequests, demoParcelRequests, demoCargoOffers
} from './demo-data.js';

const STATE_KEY = 'sapargo.demo.state';
const STATE_VERSION = 1;
const DAY_MS = 24 * 60 * 60 * 1000;
const OFFSET_MS = 6 * 60 * 60 * 1000;
const CARGO_VEHICLES = ['PORTER', 'GAZELLE', 'TRUCK'];
const VEHICLE_TYPES = ['CAR', 'MINIVAN', ...CARGO_VEHICLES];
const BODY_TYPES = ['OPEN', 'CLOSED', 'TENT', 'REFRIGERATED', 'OTHER'];

function bishkekIso(date) {
    return new Date(date.getTime() + OFFSET_MS).toISOString().slice(0, 19) + '+06:00';
}

function dayKey(date) {
    return new Date(date.getTime() + OFFSET_MS).toISOString().slice(0, 10);
}

function scheduled(day, time) {
    const base = dayKey(new Date(Date.now() + day * DAY_MS));
    return `${base}T${time}:00+06:00`;
}

function createdAt(day) {
    return bishkekIso(new Date(Date.now() + day * DAY_MS - 60 * 60 * 1000));
}

function seed() {
    const stamp = item => ({ createdAt: createdAt(item.createdDay), updatedAt: createdAt(item.createdDay) });
    return {
        version: STATE_VERSION,
        currentUserId: null,
        users: demoUsers.map(user => ({ ...structuredClone(user), password: DEMO_PASSWORD })),
        trips: demoTrips.map(({ day, time, createdDay, ...trip }) => ({ ...structuredClone(trip), departureAt: scheduled(day, time), ...stamp({ createdDay }) })),
        cargo: demoCargoRequests.map(({ day, time, createdDay, ...cargo }) => ({ ...structuredClone(cargo), departureAt: scheduled(day, time), ...stamp({ createdDay }) })),
        passengerRequests: demoPassengerRequests.map(({ createdDay, ...item }) => ({ ...item, ...stamp({ createdDay }) })),
        parcelRequests: demoParcelRequests.map(({ createdDay, ...item }) => ({ ...item, ...stamp({ createdDay }) })),
        offers: demoCargoOffers.map(({ createdDay, ...item }) => ({ ...item, ...stamp({ createdDay }) }))
    };
}

let state = load();

function load() {
    try {
        const saved = JSON.parse(sessionStorage.getItem(STATE_KEY));
        if (saved?.version === STATE_VERSION) return saved;
    } catch {
        return seed();
    }
    return seed();
}

function save() {
    try {
        sessionStorage.setItem(STATE_KEY, JSON.stringify(state));
    } catch {
        return;
    }
}

function demoFlag() {
    return new URLSearchParams(window.location.search).get('demo');
}

function respond(producer, { write = false } = {}) {
    const delay = 300 + Math.round(Math.random() * 350);
    return new Promise((resolve, reject) => {
        setTimeout(() => {
            try {
                if (demoFlag() === 'error') throw new ApiError(0, 'network_error');
                if (write && demoFlag() === 'fail') throw new ApiError(500, 'internal_error');
                const result = producer();
                if (write) save();
                resolve(result === undefined ? null : structuredClone(result));
            } catch (error) {
                reject(error);
            }
        }, delay);
    });
}

const fail = (status, code, fieldErrors = {}) => {
    throw new ApiError(status, code, fieldErrors);
};

const now = () => Date.now();
const isFuture = iso => new Date(iso).getTime() > now();
const nextId = list => list.reduce((max, item) => Math.max(max, item.id), 0) + 1;
const timestamp = () => bishkekIso(new Date());

function touch(item) {
    item.updatedAt = timestamp();
    return item;
}

function page(items, params = {}) {
    const size = Math.min(Math.max(Number(params.size) || 20, 1), 50);
    const number = Math.max(Number(params.page) || 0, 0);
    return { items: items.slice(number * size, number * size + size), page: number, size, totalElements: items.length };
}

function currentUser() {
    return state.users.find(user => user.id === state.currentUserId) || null;
}

function requireUser() {
    return currentUser() || fail(401, 'authentication_required');
}

function requirePhone(user) {
    if (!user.phone) fail(409, 'phone_required');
}

function summary(userId) {
    const user = state.users.find(item => item.id === userId);
    return { id: user.id, name: user.name };
}

function accountResponse(user) {
    const { password, ...account } = user;
    return account;
}

function publicVehicle(vehicle) {
    const { licensePlate, ...rest } = vehicle;
    return rest;
}

function findTrip(id) {
    return state.trips.find(trip => trip.id === Number(id)) || fail(404, 'not_found');
}

function findCargo(id) {
    return state.cargo.find(cargo => cargo.id === Number(id)) || fail(404, 'not_found');
}

function confirmedCount(trip) {
    const statuses = trip.status === 'COMPLETED' ? ['CONFIRMED', 'COMPLETED'] : ['CONFIRMED'];
    return state.passengerRequests.filter(item => item.tripId === trip.id && statuses.includes(item.status)).length;
}

function closeExpired() {
    let changed = false;
    for (const trip of state.trips) {
        if (trip.status !== 'PUBLISHED' || isFuture(trip.departureAt)) continue;
        for (const request of state.passengerRequests) {
            if (request.tripId === trip.id && request.status === 'PENDING') {
                request.status = 'CLOSED';
                touch(request);
                changed = true;
            }
        }
        for (const parcel of state.parcelRequests) {
            if (parcel.tripId === trip.id && ['WAITING_PRICE', 'PRICE_OFFERED'].includes(parcel.status)) {
                parcel.status = 'CLOSED';
                touch(parcel);
                changed = true;
            }
        }
    }
    for (const cargo of state.cargo) {
        if (cargo.status !== 'OPEN' || isFuture(cargo.departureAt)) continue;
        for (const offer of state.offers) {
            if (offer.cargoRequestId === cargo.id && offer.status === 'PENDING') {
                offer.status = 'NOT_SELECTED';
                touch(offer);
                changed = true;
            }
        }
    }
    if (changed) save();
}

function tripResponse(trip) {
    const driver = state.users.find(user => user.id === trip.driverId);
    const accepting = trip.status === 'PUBLISHED' && isFuture(trip.departureAt);
    const { driverId, vehicleSnapshot, ...rest } = trip;
    return {
        ...rest,
        driver: summary(driverId),
        vehicle: publicVehicle(vehicleSnapshot || driver.vehicle),
        availableSeats: Math.max(trip.offeredSeats - confirmedCount(trip), 0),
        acceptingRequests: accepting
    };
}

function cargoResponse(cargo) {
    const { clientId, ...rest } = cargo;
    return { ...rest, client: summary(clientId), acceptingOffers: cargo.status === 'OPEN' && isFuture(cargo.departureAt) };
}

function passengerResponse(request) {
    const { passengerId, ...rest } = request;
    return { ...rest, passenger: summary(passengerId) };
}

function parcelResponse(parcel) {
    const { senderId, ...rest } = parcel;
    return { ...rest, sender: summary(senderId) };
}

function offerResponse(offer) {
    const { driverId, vehicleSnapshot, ...rest } = offer;
    const driver = state.users.find(user => user.id === driverId);
    return { ...rest, driver: summary(driverId), vehicle: publicVehicle(vehicleSnapshot || driver.vehicle) };
}

const byDeparture = (a, b) => a.departureAt.localeCompare(b.departureAt) || a.id - b.id;
const byNewest = (a, b) => b.createdAt.localeCompare(a.createdAt) || b.id - a.id;

function isBlank(value) {
    return value === undefined || value === null || String(value).trim() === '';
}

function checkLength(errors, name, value, max, required = true) {
    if (isBlank(value)) {
        if (required) errors[name] = 'required';
        return;
    }
    if (String(value).trim().length > max) errors[name] = 'invalid_length';
}

function checkMoney(errors, name, value, required = true) {
    if (isBlank(value)) {
        if (required) errors[name] = 'required';
        return;
    }
    if (!/^\d{1,10}(\.\d{1,2})?$/.test(String(value))) errors[name] = 'invalid';
}

function checkLocation(errors, prefix, location) {
    if (!location || isBlank(location.label) || isBlank(location.localityKey)) errors[`${prefix}.label`] = 'required';
}

function checkDeparture(errors, value) {
    if (isBlank(value)) errors.departureAt = 'required';
    else if (Number.isNaN(new Date(value).getTime())) errors.departureAt = 'invalid';
    else if (!isFuture(value)) errors.departureAt = 'must_be_future';
}

function validateVehicle(errors, vehicle, prefix = '') {
    if (!VEHICLE_TYPES.includes(vehicle?.type)) errors[`${prefix}type`] = 'required';
    checkLength(errors, `${prefix}brand`, vehicle?.brand, 100);
    checkLength(errors, `${prefix}model`, vehicle?.model, 100);
    checkLength(errors, `${prefix}color`, vehicle?.color, 100);
    checkLength(errors, `${prefix}licensePlate`, vehicle?.licensePlate, 20);
    const seats = Number(vehicle?.passengerCapacity);
    if (isBlank(vehicle?.passengerCapacity)) errors[`${prefix}passengerCapacity`] = 'required';
    else if (!Number.isInteger(seats) || seats < 0 || seats > 60) errors[`${prefix}passengerCapacity`] = 'out_of_range';
    if (CARGO_VEHICLES.includes(vehicle?.type)) {
        if (isBlank(vehicle.loadCapacityKg)) errors[`${prefix}loadCapacityKg`] = 'required';
        else if (!(Number(vehicle.loadCapacityKg) > 0)) errors[`${prefix}loadCapacityKg`] = 'out_of_range';
        if (!BODY_TYPES.includes(vehicle.bodyType)) errors[`${prefix}bodyType`] = 'required';
    }
}

function normalizeVehicle(vehicle, id) {
    const cargo = CARGO_VEHICLES.includes(vehicle.type);
    return {
        id, type: vehicle.type, brand: vehicle.brand.trim(), model: vehicle.model.trim(), color: vehicle.color.trim(),
        licensePlate: vehicle.licensePlate.trim(), passengerCapacity: Number(vehicle.passengerCapacity),
        loadCapacityKg: cargo ? Number(vehicle.loadCapacityKg).toFixed(3) : null, bodyType: cargo ? vehicle.bodyType : null
    };
}

function nextVehicleId() {
    return state.users.reduce((max, user) => Math.max(max, user.vehicle?.id || 0), 0) + 1;
}

function contactsFor(clientId, driverId) {
    const client = state.users.find(user => user.id === clientId);
    const driver = state.users.find(user => user.id === driverId);
    return {
        client: { id: client.id, name: client.name, phone: client.phone },
        driver: { id: driver.id, name: driver.name, phone: driver.phone },
        licensePlate: driver.vehicle?.licensePlate || ''
    };
}

function money(value) {
    return Number(value).toFixed(2);
}

function requireTripOpen(trip) {
    if (trip.status !== 'PUBLISHED' || !isFuture(trip.departureAt)) fail(409, 'publication_closed');
}

function passengerRequestForParticipant(id, user) {
    const request = state.passengerRequests.find(item => item.id === Number(id)) || fail(404, 'not_found');
    const trip = findTrip(request.tripId);
    if (request.passengerId !== user.id && trip.driverId !== user.id) fail(404, 'not_found');
    return { request, trip };
}

function parcelForParticipant(id, user) {
    const parcel = state.parcelRequests.find(item => item.id === Number(id)) || fail(404, 'not_found');
    const trip = findTrip(parcel.tripId);
    if (parcel.senderId !== user.id && trip.driverId !== user.id) fail(404, 'not_found');
    return { parcel, trip };
}

function offerForParticipant(id, user) {
    const offer = state.offers.find(item => item.id === Number(id)) || fail(404, 'not_found');
    const cargo = findCargo(offer.cargoRequestId);
    if (offer.driverId !== user.id && cargo.clientId !== user.id) fail(404, 'not_found');
    return { offer, cargo };
}

export const demoServices = {
    getAccount: () => respond(() => {
        const user = currentUser();
        return user ? accountResponse(user) : null;
    }),

    login: (email, password) => respond(() => {
        const user = state.users.find(item => item.email === String(email).trim().toLowerCase());
        if (!user || user.password !== password) fail(401, 'invalid_credentials');
        state.currentUserId = user.id;
        return null;
    }, { write: true }),

    logout: () => respond(() => {
        state.currentUserId = null;
        return null;
    }, { write: true }),

    register: body => respond(() => {
        const errors = {};
        checkLength(errors, 'name', body.name, 100);
        if (isBlank(body.email)) errors.email = 'required';
        else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(body.email) || body.email.length > 254) errors.email = 'invalid_email';
        if (isBlank(body.password)) errors.password = 'required';
        else if (body.password.length < 8 || body.password.length > 64) errors.password = 'invalid_length';
        if (isBlank(body.passwordConfirmation)) errors.passwordConfirmation = 'required';
        if (body.vehicle) {
            if (isBlank(body.phone)) errors.phone = 'required';
            validateVehicle(errors, body.vehicle, 'vehicle.');
        }
        if (!isBlank(body.phone) && !/^\+[1-9]\d{7,14}$/.test(body.phone)) errors.phone = 'invalid';
        if (Object.keys(errors).length) fail(400, 'validation_failed', errors);
        if (body.password !== body.passwordConfirmation) fail(400, 'password_mismatch', { passwordConfirmation: 'password_mismatch' });
        const email = body.email.trim().toLowerCase();
        if (state.users.some(user => user.email === email)) fail(409, 'email_taken', { email: 'email_taken' });
        const user = {
            id: nextId(state.users), name: body.name.trim(), email, phone: body.phone || null,
            roles: body.vehicle ? ['CLIENT', 'DRIVER'] : ['CLIENT'], language: body.language || 'ru',
            vehicle: body.vehicle ? normalizeVehicle(body.vehicle, nextVehicleId()) : null, password: body.password
        };
        state.users.push(user);
        state.currentUserId = user.id;
        return accountResponse(user);
    }, { write: true }),

    updatePhone: phone => respond(() => {
        const user = requireUser();
        if (isBlank(phone)) fail(400, 'validation_failed', { phone: 'required' });
        if (!/^\+[1-9]\d{7,14}$/.test(phone)) fail(400, 'validation_failed', { phone: 'invalid' });
        user.phone = phone;
        return accountResponse(user);
    }, { write: true }),

    updateLanguage: language => respond(() => {
        const user = requireUser();
        if (!['ru', 'ky'].includes(language)) fail(400, 'validation_failed', { language: 'invalid' });
        user.language = language;
        return accountResponse(user);
    }, { write: true }),

    addVehicle: vehicle => respond(() => {
        const user = requireUser();
        if (user.vehicle) fail(409, 'vehicle_already_exists');
        requirePhone(user);
        const errors = {};
        validateVehicle(errors, vehicle);
        if (Object.keys(errors).length) fail(400, 'validation_failed', errors);
        user.vehicle = normalizeVehicle(vehicle, nextVehicleId());
        if (!user.roles.includes('DRIVER')) user.roles.push('DRIVER');
        return user.vehicle;
    }, { write: true }),

    searchPlaces: q => respond(() => {
        if (demoFlag() === 'places-error') fail(503, 'map_unavailable');
        const text = String(q || '').trim().toLowerCase();
        if (text.length < 2) fail(400, 'invalid_request');
        return { items: demoPlaces.filter(item => item.label.toLowerCase().includes(text)).slice(0, 10) };
    }),

    searchTrips: (params = {}) => respond(() => {
        closeExpired();
        if (demoFlag() === 'empty') return page([], params);
        const mode = params.mode || 'passenger';
        const items = state.trips.map(tripResponse)
            .filter(trip => trip.acceptingRequests)
            .filter(trip => (mode === 'parcel' ? trip.allowsParcels : trip.availableSeats > 0))
            .filter(trip => !params.fromLocalityKey || trip.from.localityKey === params.fromLocalityKey)
            .filter(trip => !params.toLocalityKey || trip.to.localityKey === params.toLocalityKey)
            .filter(trip => !params.date || dayKey(new Date(trip.departureAt)) === params.date)
            .sort(byDeparture);
        return page(items, params);
    }),

    getTrip: id => respond(() => {
        closeExpired();
        return tripResponse(findTrip(id));
    }),

    createTrip: body => respond(() => {
        const user = requireUser();
        if (!user.vehicle) fail(409, 'vehicle_required');
        requirePhone(user);
        const errors = {};
        checkLocation(errors, 'from', body.from);
        checkLocation(errors, 'to', body.to);
        checkDeparture(errors, body.departureAt);
        const seats = Number(body.offeredSeats);
        if (!Number.isInteger(seats) || seats < 0 || seats > user.vehicle.passengerCapacity) errors.offeredSeats = 'out_of_range';
        if (seats > 0) checkMoney(errors, 'pricePerPassenger', body.pricePerPassenger);
        checkLength(errors, 'comment', body.comment, 1000, false);
        if (!errors.offeredSeats && seats === 0 && !body.allowsParcels) errors.offeredSeats = 'trip_needs_capability';
        if (Object.keys(errors).length) fail(400, 'validation_failed', errors);
        const trip = {
            id: nextId(state.trips), driverId: user.id, vehicleSnapshot: structuredClone(user.vehicle),
            from: body.from, to: body.to, departureAt: body.departureAt, offeredSeats: seats,
            pricePerPassenger: seats > 0 ? money(body.pricePerPassenger) : null,
            allowsParcels: Boolean(body.allowsParcels), allowsBaggage: Boolean(body.allowsBaggage),
            comment: isBlank(body.comment) ? null : body.comment.trim(), status: 'PUBLISHED',
            createdAt: timestamp(), updatedAt: timestamp()
        };
        state.trips.push(trip);
        return tripResponse(trip);
    }, { write: true }),

    myTrips: params => respond(() => {
        closeExpired();
        const user = requireUser();
        return page(state.trips.filter(trip => trip.driverId === user.id).map(tripResponse).sort(byNewest), params);
    }),

    updateSeats: (id, offeredSeats) => respond(() => {
        const user = requireUser();
        const trip = findTrip(id);
        if (trip.driverId !== user.id) fail(403, 'forbidden');
        requireTripOpen(trip);
        const seats = Number(offeredSeats);
        const capacity = (trip.vehicleSnapshot || user.vehicle).passengerCapacity;
        if (!Number.isInteger(seats) || seats < 0 || seats > capacity) fail(400, 'validation_failed', { offeredSeats: 'out_of_range' });
        if (seats < confirmedCount(trip)) fail(409, 'seats_below_confirmed');
        if (seats > 0 && !trip.pricePerPassenger) fail(409, 'price_required');
        trip.offeredSeats = seats;
        touch(trip);
        return tripResponse(trip);
    }, { write: true }),

    cancelTrip: id => respond(() => {
        const user = requireUser();
        const trip = findTrip(id);
        if (trip.driverId !== user.id) fail(403, 'forbidden');
        if (trip.status === 'CANCELLED') return tripResponse(trip);
        if (trip.status !== 'PUBLISHED') fail(409, 'invalid_state');
        trip.status = 'CANCELLED';
        touch(trip);
        state.passengerRequests.filter(item => item.tripId === trip.id && ['PENDING', 'CONFIRMED'].includes(item.status))
            .forEach(item => touch(Object.assign(item, { status: 'CANCELLED' })));
        state.parcelRequests.filter(item => item.tripId === trip.id && ['WAITING_PRICE', 'PRICE_OFFERED', 'CONFIRMED'].includes(item.status))
            .forEach(item => touch(Object.assign(item, { status: 'CANCELLED' })));
        return tripResponse(trip);
    }, { write: true }),

    completeTrip: id => respond(() => {
        const user = requireUser();
        const trip = findTrip(id);
        if (trip.driverId !== user.id) fail(403, 'forbidden');
        if (trip.status === 'COMPLETED') return tripResponse(trip);
        if (trip.status !== 'PUBLISHED') fail(409, 'invalid_state');
        trip.status = 'COMPLETED';
        touch(trip);
        state.passengerRequests.filter(item => item.tripId === trip.id).forEach(item => {
            if (item.status === 'CONFIRMED') touch(Object.assign(item, { status: 'COMPLETED' }));
            if (item.status === 'PENDING') touch(Object.assign(item, { status: 'CLOSED' }));
        });
        state.parcelRequests.filter(item => item.tripId === trip.id).forEach(item => {
            if (item.status === 'CONFIRMED') touch(Object.assign(item, { status: 'COMPLETED' }));
            if (['WAITING_PRICE', 'PRICE_OFFERED'].includes(item.status)) touch(Object.assign(item, { status: 'CLOSED' }));
        });
        return tripResponse(trip);
    }, { write: true }),

    searchCargo: (params = {}) => respond(() => {
        closeExpired();
        if (demoFlag() === 'empty') return page([], params);
        const items = state.cargo.map(cargoResponse)
            .filter(cargo => cargo.acceptingOffers)
            .filter(cargo => !params.fromLocalityKey || cargo.from.localityKey === params.fromLocalityKey)
            .filter(cargo => !params.toLocalityKey || cargo.to.localityKey === params.toLocalityKey)
            .filter(cargo => !params.date || dayKey(new Date(cargo.departureAt)) === params.date)
            .filter(cargo => !params.vehicleType || cargo.vehicleType === params.vehicleType)
            .sort(byDeparture);
        return page(items, params);
    }),

    getCargo: id => respond(() => {
        closeExpired();
        return cargoResponse(findCargo(id));
    }),

    createCargo: body => respond(() => {
        const user = requireUser();
        requirePhone(user);
        const errors = {};
        checkLocation(errors, 'from', body.from);
        checkLocation(errors, 'to', body.to);
        checkDeparture(errors, body.departureAt);
        if (!CARGO_VEHICLES.includes(body.vehicleType)) errors.vehicleType = 'required';
        checkLength(errors, 'cargoType', body.cargoType, 200);
        if (isBlank(body.weightKg)) errors.weightKg = 'required';
        else if (!(Number(body.weightKg) > 0)) errors.weightKg = 'out_of_range';
        checkLength(errors, 'dimensions', body.dimensions, 1000);
        checkMoney(errors, 'budget', body.budget);
        checkLength(errors, 'comment', body.comment, 1000, false);
        if (Object.keys(errors).length) fail(400, 'validation_failed', errors);
        const cargo = {
            id: nextId(state.cargo), clientId: user.id, from: body.from, to: body.to, departureAt: body.departureAt,
            vehicleType: body.vehicleType, cargoType: body.cargoType.trim(), weightKg: Number(body.weightKg).toFixed(3),
            dimensions: body.dimensions.trim(), budget: money(body.budget),
            comment: isBlank(body.comment) ? null : body.comment.trim(), status: 'OPEN',
            createdAt: timestamp(), updatedAt: timestamp()
        };
        state.cargo.push(cargo);
        return cargoResponse(cargo);
    }, { write: true }),

    myCargo: params => respond(() => {
        closeExpired();
        const user = requireUser();
        return page(state.cargo.filter(cargo => cargo.clientId === user.id).map(cargoResponse).sort(byNewest), params);
    }),

    cancelCargo: id => respond(() => {
        const user = requireUser();
        const cargo = findCargo(id);
        const accepted = state.offers.find(offer => offer.cargoRequestId === cargo.id && offer.status === 'ACCEPTED');
        if (cargo.clientId !== user.id && accepted?.driverId !== user.id) fail(403, 'forbidden');
        if (cargo.status === 'CANCELLED') return cargoResponse(cargo);
        if (!['OPEN', 'DRIVER_SELECTED'].includes(cargo.status)) fail(409, 'invalid_state');
        cargo.status = 'CANCELLED';
        touch(cargo);
        state.offers.filter(offer => offer.cargoRequestId === cargo.id && offer.status === 'PENDING')
            .forEach(offer => touch(Object.assign(offer, { status: 'NOT_SELECTED' })));
        return cargoResponse(cargo);
    }, { write: true }),

    completeCargo: id => respond(() => {
        const user = requireUser();
        const cargo = findCargo(id);
        const accepted = state.offers.find(offer => offer.cargoRequestId === cargo.id && offer.status === 'ACCEPTED');
        if (accepted?.driverId !== user.id) fail(403, 'forbidden');
        if (cargo.status === 'COMPLETED') return cargoResponse(cargo);
        if (cargo.status !== 'DRIVER_SELECTED') fail(409, 'invalid_state');
        cargo.status = 'COMPLETED';
        touch(cargo);
        return cargoResponse(cargo);
    }, { write: true }),

    sendPassengerRequest: tripId => respond(() => {
        const user = requireUser();
        const trip = findTrip(tripId);
        if (trip.driverId === user.id) fail(403, 'self_request');
        requirePhone(user);
        requireTripOpen(trip);
        if (state.passengerRequests.some(item => item.tripId === trip.id && item.passengerId === user.id && ['PENDING', 'CONFIRMED'].includes(item.status))) {
            fail(409, 'duplicate_request');
        }
        if (trip.offeredSeats - confirmedCount(trip) <= 0) fail(409, 'no_seats');
        const request = { id: nextId(state.passengerRequests), tripId: trip.id, passengerId: user.id, status: 'PENDING', agreedPrice: null, createdAt: timestamp(), updatedAt: timestamp() };
        state.passengerRequests.push(request);
        return passengerResponse(request);
    }, { write: true }),

    tripPassengerRequests: (tripId, params) => respond(() => {
        closeExpired();
        const user = requireUser();
        const trip = findTrip(tripId);
        if (trip.driverId !== user.id) fail(403, 'forbidden');
        return page(state.passengerRequests.filter(item => item.tripId === trip.id).sort(byNewest).map(passengerResponse), params);
    }),

    myPassengerRequests: params => respond(() => {
        closeExpired();
        const user = requireUser();
        return page(state.passengerRequests.filter(item => item.passengerId === user.id).sort(byNewest).map(passengerResponse), params);
    }),

    confirmPassenger: id => respond(() => {
        const user = requireUser();
        const { request, trip } = passengerRequestForParticipant(id, user);
        if (trip.driverId !== user.id) fail(403, 'forbidden');
        if (request.status === 'CONFIRMED') return passengerResponse(request);
        if (request.status !== 'PENDING') fail(409, 'invalid_state');
        requireTripOpen(trip);
        if (trip.offeredSeats - confirmedCount(trip) <= 0) fail(409, 'no_seats');
        request.status = 'CONFIRMED';
        request.agreedPrice = trip.pricePerPassenger;
        touch(request);
        return passengerResponse(request);
    }, { write: true }),

    rejectPassenger: id => respond(() => {
        const user = requireUser();
        const { request, trip } = passengerRequestForParticipant(id, user);
        if (trip.driverId !== user.id) fail(403, 'forbidden');
        if (request.status === 'REJECTED') return passengerResponse(request);
        if (request.status !== 'PENDING') fail(409, 'invalid_state');
        request.status = 'REJECTED';
        touch(request);
        return passengerResponse(request);
    }, { write: true }),

    cancelPassenger: id => respond(() => {
        const user = requireUser();
        const { request } = passengerRequestForParticipant(id, user);
        if (request.status === 'CANCELLED') return passengerResponse(request);
        if (!['PENDING', 'CONFIRMED'].includes(request.status)) fail(409, 'invalid_state');
        request.status = 'CANCELLED';
        touch(request);
        return passengerResponse(request);
    }, { write: true }),

    passengerContacts: id => respond(() => {
        const user = requireUser();
        const { request, trip } = passengerRequestForParticipant(id, user);
        if (!['CONFIRMED', 'COMPLETED'].includes(request.status)) fail(409, 'contacts_unavailable');
        return contactsFor(request.passengerId, trip.driverId);
    }),

    sendParcelRequest: (tripId, description) => respond(() => {
        const user = requireUser();
        const trip = findTrip(tripId);
        if (trip.driverId === user.id) fail(403, 'self_request');
        requirePhone(user);
        if (!trip.allowsParcels) fail(409, 'parcels_not_allowed');
        requireTripOpen(trip);
        const errors = {};
        checkLength(errors, 'description', description, 1000);
        if (Object.keys(errors).length) fail(400, 'validation_failed', errors);
        const parcel = { id: nextId(state.parcelRequests), tripId: trip.id, senderId: user.id, description: description.trim(), price: null, status: 'WAITING_PRICE', createdAt: timestamp(), updatedAt: timestamp() };
        state.parcelRequests.push(parcel);
        return parcelResponse(parcel);
    }, { write: true }),

    tripParcelRequests: (tripId, params) => respond(() => {
        closeExpired();
        const user = requireUser();
        const trip = findTrip(tripId);
        if (trip.driverId !== user.id) fail(403, 'forbidden');
        return page(state.parcelRequests.filter(item => item.tripId === trip.id).sort(byNewest).map(parcelResponse), params);
    }),

    myParcelRequests: params => respond(() => {
        closeExpired();
        const user = requireUser();
        return page(state.parcelRequests.filter(item => item.senderId === user.id).sort(byNewest).map(parcelResponse), params);
    }),

    quoteParcel: (id, price) => respond(() => {
        const user = requireUser();
        const { parcel, trip } = parcelForParticipant(id, user);
        if (trip.driverId !== user.id) fail(403, 'forbidden');
        if (parcel.status !== 'WAITING_PRICE') fail(409, 'invalid_state');
        requireTripOpen(trip);
        const errors = {};
        checkMoney(errors, 'price', price);
        if (Object.keys(errors).length) fail(400, 'validation_failed', errors);
        parcel.price = money(price);
        parcel.status = 'PRICE_OFFERED';
        touch(parcel);
        return parcelResponse(parcel);
    }, { write: true }),

    acceptParcel: id => respond(() => {
        const user = requireUser();
        const { parcel, trip } = parcelForParticipant(id, user);
        if (parcel.senderId !== user.id) fail(403, 'forbidden');
        if (parcel.status === 'CONFIRMED') return parcelResponse(parcel);
        if (parcel.status !== 'PRICE_OFFERED') fail(409, 'invalid_state');
        requireTripOpen(trip);
        parcel.status = 'CONFIRMED';
        touch(parcel);
        return parcelResponse(parcel);
    }, { write: true }),

    rejectParcel: id => respond(() => {
        const user = requireUser();
        const { parcel, trip } = parcelForParticipant(id, user);
        if (parcel.status === 'REJECTED') return parcelResponse(parcel);
        const driverCan = trip.driverId === user.id && parcel.status === 'WAITING_PRICE';
        const senderCan = parcel.senderId === user.id && parcel.status === 'PRICE_OFFERED';
        if (!driverCan && !senderCan) fail(409, 'invalid_state');
        parcel.status = 'REJECTED';
        touch(parcel);
        return parcelResponse(parcel);
    }, { write: true }),

    cancelParcel: id => respond(() => {
        const user = requireUser();
        const { parcel } = parcelForParticipant(id, user);
        if (parcel.status === 'CANCELLED') return parcelResponse(parcel);
        if (!['WAITING_PRICE', 'PRICE_OFFERED', 'CONFIRMED'].includes(parcel.status)) fail(409, 'invalid_state');
        parcel.status = 'CANCELLED';
        touch(parcel);
        return parcelResponse(parcel);
    }, { write: true }),

    parcelContacts: id => respond(() => {
        const user = requireUser();
        const { parcel, trip } = parcelForParticipant(id, user);
        if (!['CONFIRMED', 'COMPLETED'].includes(parcel.status)) fail(409, 'contacts_unavailable');
        return contactsFor(parcel.senderId, trip.driverId);
    }),

    sendOffer: (cargoId, body) => respond(() => {
        const user = requireUser();
        const cargo = findCargo(cargoId);
        if (cargo.clientId === user.id) fail(403, 'self_request');
        if (!user.vehicle) fail(409, 'vehicle_required');
        requirePhone(user);
        if (cargo.status !== 'OPEN' || !isFuture(cargo.departureAt)) fail(409, 'publication_closed');
        if (user.vehicle.type !== cargo.vehicleType) fail(409, 'vehicle_type_mismatch');
        if (state.offers.some(offer => offer.cargoRequestId === cargo.id && offer.driverId === user.id && ['PENDING', 'ACCEPTED'].includes(offer.status))) {
            fail(409, 'duplicate_offer');
        }
        const errors = {};
        checkMoney(errors, 'price', body.price);
        checkLength(errors, 'comment', body.comment, 1000, false);
        if (Object.keys(errors).length) fail(400, 'validation_failed', errors);
        const offer = {
            id: nextId(state.offers), cargoRequestId: cargo.id, driverId: user.id, vehicleSnapshot: structuredClone(user.vehicle),
            price: money(body.price), comment: isBlank(body.comment) ? null : body.comment.trim(), status: 'PENDING',
            createdAt: timestamp(), updatedAt: timestamp()
        };
        state.offers.push(offer);
        return offerResponse(offer);
    }, { write: true }),

    cargoOffers: (cargoId, params) => respond(() => {
        closeExpired();
        const user = requireUser();
        const cargo = findCargo(cargoId);
        if (cargo.clientId !== user.id) fail(403, 'forbidden');
        return page(state.offers.filter(offer => offer.cargoRequestId === cargo.id).sort(byNewest).map(offerResponse), params);
    }),

    myCargoOffers: params => respond(() => {
        closeExpired();
        const user = requireUser();
        return page(state.offers.filter(offer => offer.driverId === user.id).sort(byNewest).map(offerResponse), params);
    }),

    acceptOffer: id => respond(() => {
        const user = requireUser();
        const { offer, cargo } = offerForParticipant(id, user);
        if (cargo.clientId !== user.id) fail(403, 'forbidden');
        if (offer.status === 'ACCEPTED') return offerResponse(offer);
        if (cargo.status === 'DRIVER_SELECTED') fail(409, 'driver_already_selected');
        if (cargo.status !== 'OPEN' || !isFuture(cargo.departureAt)) fail(409, 'publication_closed');
        if (offer.status !== 'PENDING') fail(409, 'invalid_state');
        offer.status = 'ACCEPTED';
        touch(offer);
        cargo.status = 'DRIVER_SELECTED';
        touch(cargo);
        state.offers.filter(item => item.cargoRequestId === cargo.id && item.id !== offer.id && item.status === 'PENDING')
            .forEach(item => touch(Object.assign(item, { status: 'NOT_SELECTED' })));
        return offerResponse(offer);
    }, { write: true }),

    withdrawOffer: id => respond(() => {
        const user = requireUser();
        const { offer } = offerForParticipant(id, user);
        if (offer.driverId !== user.id) fail(403, 'forbidden');
        if (offer.status === 'WITHDRAWN') return offerResponse(offer);
        if (offer.status !== 'PENDING') fail(409, 'invalid_state');
        offer.status = 'WITHDRAWN';
        touch(offer);
        return offerResponse(offer);
    }, { write: true }),

    offerContacts: id => respond(() => {
        const user = requireUser();
        const { offer, cargo } = offerForParticipant(id, user);
        if (offer.status !== 'ACCEPTED' || !['DRIVER_SELECTED', 'COMPLETED'].includes(cargo.status)) fail(409, 'contacts_unavailable');
        return contactsFor(cargo.clientId, offer.driverId);
    })
};

export const demoAccounts = demoUsers.map(user => ({ name: user.name, email: user.email, driver: Boolean(user.vehicle), phone: Boolean(user.phone) }));
export { DEMO_PASSWORD };
