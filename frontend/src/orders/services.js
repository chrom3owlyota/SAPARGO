import { request, query } from '../api';

export function createServices(signal) {
    const get = (path, params) => request(query(path, params), { signal });
    return {
        myCargo: (params) => get('/api/my/cargo-requests', params),
        cargoOffers: (id, params) => get(`/api/cargo-requests/${id}/offers`, params),
        getCargo: (id) => get(`/api/cargo-requests/${id}`),
        myCargoOffers: (params) => get('/api/my/cargo-offers', params),
        myParcelOrders: (params) => get('/api/my/parcel-orders', params),
        parcelOffers: (id, params) => get(`/api/parcel-orders/${id}/offers`, params),
        getParcelOrder: (id) => get(`/api/parcel-orders/${id}`),
        myParcelOffers: (params) => get('/api/my/parcel-offers', params),
        myRideRequests: (params) => get('/api/my/ride-requests', params),
        rideOffers: (id, params) => get(`/api/ride-requests/${id}/offers`, params),
        getRideRequest: (id) => get(`/api/ride-requests/${id}`),
        myRideOffers: (params) => get('/api/my/ride-offers', params),
        myTrips: (params) => get('/api/my/trips', params),
        getTrip: (id) => get(`/api/trips/${id}`),
        tripPassengerRequests: (id, params) => get(`/api/trips/${id}/passenger-requests`, params),
        myPassengerRequests: (params) => get('/api/my/passenger-requests', params),
        tripParcelRequests: (id, params) => get(`/api/trips/${id}/parcel-requests`, params),
        myParcelRequests: (params) => get('/api/my/parcel-requests', params),
        myFreeTransports: (params) => get('/api/my/free-transports', params),
        getFreeTransport: (id) => get(`/api/free-transports/${id}`),
        myFreeTransportRequests: (params) => get('/api/my/free-transport-requests', params),
    };
}

export async function loadAllPages(loader, params = {}) {
    const items = [];
    for (let page = 0; ; page += 1) {
        const result = await loader({ ...params, page, size: 50 });
        items.push(...result.items);
        if (!result.items.length || items.length >= result.totalElements) break;
    }
    return { items };
}
