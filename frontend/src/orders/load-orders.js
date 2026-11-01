import { createServices, loadAllPages } from './services.js';

export async function loadOrders(account, role, scope = 'active', signal) {
    const services = createServices(signal);
    const groups = ['attention', 'agreed', 'waiting', 'history'];
    const accepted = new Set(['ACCEPTED', 'CONFIRMED']);
    const completed = new Set(['COMPLETED', 'CANCELLED']);

    const clientPublications = [
        {
            type: 'cargo',
            kind: 'cargo',
            mine: services.myCargo,
            offers: services.cargoOffers,
            owner: 'client',
            scoped: true,
        },
        {
            type: 'parcel',
            kind: 'parcelOrder',
            mine: services.myParcelOrders,
            offers: services.parcelOffers,
            owner: 'sender',
        },
        {
            type: 'ride',
            kind: 'ride',
            mine: services.myRideRequests,
            offers: services.rideOffers,
            owner: 'passenger',
        },
    ];

    const driverOffers = [
        {
            type: 'cargo',
            kind: 'offer',
            mine: services.myCargoOffers,
            parent: services.getCargo,
            parentId: 'cargoRequestId',
            owner: 'client',
        },
        {
            type: 'parcel',
            kind: 'parcelOffer',
            mine: services.myParcelOffers,
            parent: services.getParcelOrder,
            parentId: 'parcelOrderId',
            owner: 'sender',
        },
        {
            type: 'ride',
            kind: 'offer',
            mine: services.myRideOffers,
            parent: services.getRideRequest,
            parentId: 'rideRequestId',
            owner: 'passenger',
        },
    ];

    async function items(loader, params = {}) {
        return (await loadAllPages(loader, params)).items;
    }

    async function parents(records, idKey, loader) {
        const ids = [...new Set(records.map((record) => record[idKey]))];
        return new Map(await Promise.all(ids.map(async (id) => [id, await loader(id)])));
    }

    function detailHref(type, id) {
        return `/details.html?type=${type}&id=${encodeURIComponent(id)}&from=my`;
    }

    function belongsToScope(active, scope) {
        return scope === 'history' ? !active : active;
    }

    function sortRecords(records) {
        return records.sort(
            (a, b) =>
                groups.indexOf(a.group) - groups.indexOf(b.group) ||
                String(b.createdAt || '').localeCompare(String(a.createdAt || '')),
        );
    }

    function baseRecord(type, parent, scope) {
        return {
            id: `${type}:${parent.id}`,
            type: parent.requestType === 'ANIMALS' ? 'animals' : type,
            route: parent,
            date: parent.date,
            departureAt: parent.departureAt,
            createdAt: parent.createdAt,
            href: detailHref(parent.requestType === 'ANIMALS' ? 'animals' : type, parent.id),
            group: scope === 'history' ? 'history' : 'waiting',
            statusKey: `status.${type === 'parcel' ? 'parcelOrder' : type}.${parent.status}`,
            price: type === 'ride' ? parent.desiredPrice : parent.budget,
            priceKey: type === 'ride' ? 'orders.desiredPrice' : 'my.budget',
            description: type === 'cargo' ? parent.cargoType : type === 'parcel' ? parent.description : null,
            weightKg: parent.weightKg,
            actionKey: 'my.open',
            publication: false,
            reviews: [],
        };
    }

    function ownerPublication(definition, parent, offers, scope) {
        const chosen = offers.find((offer) => offer.status === 'ACCEPTED');
        const pending = offers.filter((offer) => offer.status === 'PENDING');
        const selected = parent.status === 'DRIVER_SELECTED';
        const record = baseRecord(definition.type, parent, scope);
        record.publication = true;
        record.hasOrder = scope === 'history' || selected || pending.length > 0;
        if (scope !== 'history')
            record.group = selected ? 'agreed' : pending.length ? 'attention' : 'waiting';
        record.offerCount = pending.length;
        if (parent.status === 'OPEN' && scope === 'history') record.statusKey = 'orders.expired';
        if (selected || (chosen && completed.has(parent.status))) {
            record.price = chosen?.price ?? null;
            record.priceKey = 'my.price';
            record.person = chosen?.driver;
            record.vehicle = chosen?.vehicle;
        }
        if (record.group === 'attention') record.actionKey = 'orders.chooseCarrier';
        if (definition.type === 'cargo' && chosen && parent.status === 'COMPLETED') {
            record.reviews.push({ type: 'cargo', id: parent.id, state: chosen, recipient: chosen.driver });
        } else if (definition.type !== 'cargo' && chosen && parent.status === 'COMPLETED') {
            const type = definition.type === 'parcel' ? 'parcelOrder' : 'ride';
            record.reviews.push({ type, id: parent.id, state: chosen, recipient: chosen.driver });
        }
        return record;
    }

    async function loadClientPublications(scope) {
        const sets = await Promise.all(
            clientPublications.map(async (definition) => {
                let owned = await items(definition.mine, definition.scoped ? { scope } : {});
                if (!definition.scoped)
                    owned = owned.filter((parent) =>
                        belongsToScope(parent.active || parent.status === 'DRIVER_SELECTED', scope),
                    );
                return Promise.all(
                    owned.map(async (parent) => {
                        const offers = await items((params) => definition.offers(parent.id, params));
                        return ownerPublication(definition, parent, offers, scope);
                    }),
                );
            }),
        );
        return sets.flat();
    }

    async function loadClientTripRequests(scope) {
        const [passengers, parcels] = await Promise.all([
            items(services.myPassengerRequests, { scope }),
            items(services.myParcelRequests, { scope }),
        ]);
        const trips = await parents([...passengers, ...parcels], 'tripId', services.getTrip);
        return [
            ...passengers.map((request) => ({ request, kind: 'passenger' })),
            ...parcels.map((request) => ({ request, kind: 'parcel' })),
        ].map(({ request, kind }) => {
            const trip = trips.get(request.tripId);
            const record = baseRecord('trip', trip, scope);
            record.id = `${kind}-request:${request.id}`;
            record.createdAt = request.createdAt;
            record.type = kind === 'passenger' ? 'trip' : 'parcel';
            record.statusKey = `status.${kind}.${request.status}`;
            record.group =
                scope === 'history'
                    ? 'history'
                    : accepted.has(request.status)
                      ? 'agreed'
                      : request.status === 'PRICE_OFFERED'
                        ? 'attention'
                        : 'waiting';
            record.price =
                kind === 'passenger' ? (request.agreedPrice ?? trip.pricePerPassenger) : request.price;
            record.priceKey = 'my.price';
            record.description = request.description;
            record.person = trip.driver;
            record.vehicle = trip.vehicle;
            if (request.status === 'PRICE_OFFERED') record.actionKey = 'orders.reviewPrice';
            record.reviews.push({ type: kind, id: request.id, state: request, recipient: trip.driver });
            return record;
        });
    }

    async function loadDriverOffers(scope) {
        const sets = await Promise.all(
            driverOffers.map(async (definition) => {
                const offers = await items(definition.mine, { scope });
                const publications = await parents(offers, definition.parentId, definition.parent);
                return offers.map((offer) => {
                    const parent = publications.get(offer[definition.parentId]);
                    const record = baseRecord(definition.type, parent, scope);
                    record.id = `${definition.type}-offer:${offer.id}`;
                    record.createdAt = offer.createdAt;
                    record.statusKey = `status.${definition.kind}.${offer.status}`;
                    record.group =
                        scope === 'history' ? 'history' : offer.status === 'ACCEPTED' ? 'agreed' : 'waiting';
                    record.price = offer.price;
                    record.priceKey = offer.status === 'ACCEPTED' ? 'my.price' : 'my.offeredPrice';
                    record.person = parent[definition.owner];
                    if (offer.status === 'ACCEPTED' && completed.has(parent.status)) {
                        record.statusKey = `status.${definition.type === 'parcel' ? 'parcelOrder' : definition.type}.${parent.status}`;
                    }
                    if (definition.type === 'cargo' && offer.status === 'ACCEPTED') {
                        record.reviews.push({
                            type: 'cargo',
                            id: parent.id,
                            state: offer,
                            recipient: parent.client,
                        });
                    } else if (
                        definition.type !== 'cargo' &&
                        offer.status === 'ACCEPTED' &&
                        parent.status === 'COMPLETED'
                    ) {
                        const type = definition.type === 'parcel' ? 'parcelOrder' : 'ride';
                        record.reviews.push({
                            type,
                            id: parent.id,
                            state: offer,
                            recipient: parent[definition.owner],
                        });
                    }
                    return record;
                });
            }),
        );
        return sets.flat();
    }

    async function loadDriverTrips(scope) {
        const trips = await items(services.myTrips, { scope });
        return Promise.all(
            trips.map(async (trip) => {
                const [passengers, parcels] = await Promise.all([
                    items((params) => services.tripPassengerRequests(trip.id, params)),
                    items((params) => services.tripParcelRequests(trip.id, params)),
                ]);
                const requests = [...passengers, ...parcels];
                const pending = requests.filter((request) =>
                    ['PENDING', 'WAITING_PRICE'].includes(request.status),
                );
                const confirmed = requests.filter((request) => request.status === 'CONFIRMED');
                const waiting = parcels.filter((request) => request.status === 'PRICE_OFFERED');
                const record = baseRecord('trip', trip, scope);
                record.publication = true;
                record.hasOrder =
                    scope === 'history' || pending.length + confirmed.length + waiting.length > 0;
                record.group =
                    scope === 'history'
                        ? 'history'
                        : pending.length
                          ? 'attention'
                          : confirmed.length
                            ? 'agreed'
                            : 'waiting';
                record.requestCount = pending.length;
                record.confirmedCount = confirmed.length;
                record.price = trip.pricePerPassenger;
                record.priceKey = 'my.pricePerPassenger';
                record.vehicle = trip.vehicle;
                if (record.group === 'attention') record.actionKey = 'orders.reviewRequests';
                if (trip.status === 'COMPLETED') {
                    record.reviews.push(
                        ...passengers.map((state) => ({
                            type: 'passenger',
                            id: state.id,
                            state,
                            recipient: state.passenger,
                        })),
                        ...parcels.map((state) => ({
                            type: 'parcel',
                            id: state.id,
                            state,
                            recipient: state.sender,
                        })),
                    );
                }
                return record;
            }),
        );
    }

    function freeTransportPublication(transport, scope) {
        const record = baseRecord('free-transport', transport, scope);
        record.statusKey = `status.freeTransport.${transport.status === 'OPEN' && !transport.active ? 'EXPIRED' : transport.status}`;
        record.publication = true;
        record.hasOrder = false;
        record.price = transport.priceUnit === 'NEGOTIABLE' ? null : transport.price;
        record.priceKey =
            transport.priceUnit === 'NEGOTIABLE'
                ? 'freeTransport.priceUnits.NEGOTIABLE'
                : `freeTransport.priceSuffix.${transport.priceUnit}`;
        record.vehicle = transport.vehicle;
        record.period = transport;
        return record;
    }

    async function loadFreeTransport(account, role, scope) {
        const [requests, owned] = await Promise.all([
            items(services.myFreeTransportRequests, { scope }),
            role === 'driver' ? items(services.myFreeTransports) : Promise.resolve([]),
        ]);
        const transports = new Map(owned.map((transport) => [transport.id, transport]));
        const missing = requests.filter((request) => !transports.has(request.freeTransportId));
        for (const [id, transport] of await parents(missing, 'freeTransportId', services.getFreeTransport))
            transports.set(id, transport);
        const publications = owned
            .filter((transport) => belongsToScope(transport.active || transport.status === 'BOOKED', scope))
            .map((transport) => freeTransportPublication(transport, scope));
        const orders = [];
        const pendingGroups = new Map();
        for (const request of requests) {
            const transport = transports.get(request.freeTransportId);
            const isDriver = transport.driver.id === account.id;
            if ((role === 'driver') !== isDriver) continue;
            if (role !== 'driver' && request.client.id !== account.id) continue;
            if (isDriver && scope !== 'history' && request.status === 'PENDING') {
                if (pendingGroups.has(transport.id)) {
                    pendingGroups.get(transport.id).requestCount += 1;
                    continue;
                }
            }
            const record = baseRecord('free-transport', transport, scope);
            record.id = `free-request:${request.id}`;
            record.createdAt = request.createdAt;
            record.date = request.date;
            record.description = request.description;
            record.statusKey = `status.freeTransportRequest.${request.status}`;
            record.group =
                scope === 'history'
                    ? 'history'
                    : request.status === 'ACCEPTED'
                      ? 'agreed'
                      : isDriver
                        ? 'attention'
                        : 'waiting';
            record.price = transport.priceUnit === 'NEGOTIABLE' ? null : transport.price;
            record.priceKey =
                transport.priceUnit === 'NEGOTIABLE'
                    ? 'freeTransport.priceUnits.NEGOTIABLE'
                    : `freeTransport.priceSuffix.${transport.priceUnit}`;
            record.person = isDriver ? request.client : transport.driver;
            record.vehicle = isDriver ? null : transport.vehicle;
            if (request.status === 'COMPLETED') {
                record.reviews.push({
                    type: 'freeTransportRequest',
                    id: request.id,
                    state: request,
                    recipient: record.person,
                });
            }
            if (isDriver && request.status === 'PENDING' && scope !== 'history') {
                record.actionKey = 'orders.reviewRequests';
                record.requestCount = 1;
                record.description = null;
                record.person = null;
                pendingGroups.set(transport.id, record);
            }
            orders.push(record);
        }
        return { orders, publications };
    }

    async function collectOrders(account, role, scope = 'active') {
        if (!account) return { orders: [], publications: [] };
        const driver = role === 'driver' && Boolean(account.vehicle);
        const [owned, requests, free] = await Promise.all([
            driver ? loadDriverTrips(scope) : loadClientPublications(scope),
            driver ? loadDriverOffers(scope) : loadClientTripRequests(scope),
            loadFreeTransport(account, driver ? 'driver' : 'client', scope),
        ]);
        return {
            orders: sortRecords([...owned.filter((record) => record.hasOrder), ...requests, ...free.orders]),
            publications: sortRecords([...owned, ...free.publications]),
        };
    }

    return collectOrders(account, role, scope);
}
