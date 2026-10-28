import { request, ApiError } from '../api';

export function createServices(signal) {
    const apiRequest = (path, options = {}) => request(path, { ...options, signal });
    const apiLogin = (email, password) =>
        apiRequest('/api/auth/login', { method: 'POST', body: new URLSearchParams({ email, password }) });
    const apiLogout = () => apiRequest('/api/auth/logout', { method: 'POST' });
    function query(path, params = {}) {
        const search = new URLSearchParams();
        Object.entries(params).forEach(([key, value]) => {
            if (value !== undefined && value !== null && value !== '') search.set(key, value);
        });
        const text = search.toString();
        return text ? `${path}?${text}` : path;
    }

    const post = (path, body) => apiRequest(path, { method: 'POST', body });
    const patch = (path, body) => apiRequest(path, { method: 'PATCH', body });
    const put = (path, body) => apiRequest(path, { method: 'PUT', body });

    const serverServices = {
        async getAccount() {
            try {
                return await apiRequest('/api/account');
            } catch (error) {
                if (error instanceof ApiError && error.status === 401) return null;
                throw error;
            }
        },
        login: (email, password) => apiLogin(email, password),
        logout: () => apiLogout(),
        register: (body) => post('/api/auth/register', body),
        updatePhone: (phone) => patch('/api/account/phone', { phone }),
        updateLanguage: (language) => patch('/api/account/language', { language }),
        addVehicle: (vehicle) => post('/api/account/vehicle', vehicle),
        updateName: (name) => patch('/api/account/name', { name }),
        updateVehicle: (vehicle) => put('/api/account/vehicle', vehicle),
        getPublicProfile: (id) => apiRequest(`/api/users/${encodeURIComponent(id)}`),

        searchPlaces: (q, language, { signal, suggest = false } = {}) =>
            apiRequest(query('/api/maps/places', { q, language, ...(suggest ? { suggest: true } : {}) }), {
                signal,
            }),
        popularDirections: () => apiRequest('/api/directions/popular'),

        searchTrips: (params) => apiRequest(query('/api/trips', params)),
        searchFreeTransports: (params) => apiRequest(query('/api/free-transports', params)),
        getFreeTransport: (id) => apiRequest(`/api/free-transports/${id}`),
        createFreeTransport: (body) => post('/api/free-transports', body),
        myFreeTransports: (params) => apiRequest(query('/api/my/free-transports', params)),
        withdrawFreeTransport: (id) => post(`/api/free-transports/${id}/withdraw`),
        driverFreeTransports: (id, params) => apiRequest(query(`/api/users/${id}/free-transports`, params)),
        sendFreeTransportRequest: (id, body) => post(`/api/free-transports/${id}/requests`, body),
        freeTransportRequests: (id, params) =>
            apiRequest(query(`/api/free-transports/${id}/requests`, params)),
        myFreeTransportRequests: (params) => apiRequest(query('/api/my/free-transport-requests', params)),
        acceptFreeTransportRequest: (id) => post(`/api/free-transport-requests/${id}/accept`),
        rejectFreeTransportRequest: (id) => post(`/api/free-transport-requests/${id}/reject`),
        cancelFreeTransportRequest: (id) => post(`/api/free-transport-requests/${id}/cancel`),
        completeFreeTransportRequest: (id) => post(`/api/free-transport-requests/${id}/complete`),
        freeTransportRequestContacts: (id) => apiRequest(`/api/free-transport-requests/${id}/contacts`),
        getTrip: (id) => apiRequest(`/api/trips/${id}`),
        createTrip: (body) => post('/api/trips', body),
        myTrips: (params) => apiRequest(query('/api/my/trips', params)),
        updateSeats: (id, offeredSeats) => patch(`/api/trips/${id}/seats`, { offeredSeats }),
        cancelTrip: (id) => post(`/api/trips/${id}/cancel`),
        completeTrip: (id) => post(`/api/trips/${id}/complete`),
        tripMatches: (id) => apiRequest(`/api/trips/${id}/matches`),

        searchCargo: (params) => apiRequest(query('/api/cargo-requests', params)),
        getCargo: (id) => apiRequest(`/api/cargo-requests/${id}`),
        createCargo: (body) => post('/api/cargo-requests', body),
        myCargo: (params) => apiRequest(query('/api/my/cargo-requests', params)),
        cancelCargo: (id) => post(`/api/cargo-requests/${id}/cancel`),
        completeCargo: (id) => post(`/api/cargo-requests/${id}/complete`),

        searchParcelOrders: (params) => apiRequest(query('/api/parcel-orders', params)),
        getParcelOrder: (id) => apiRequest(`/api/parcel-orders/${id}`),
        createParcelOrder: (body) => post('/api/parcel-orders', body),
        myParcelOrders: (params) => apiRequest(query('/api/my/parcel-orders', params)),
        cancelParcelOrder: (id) => post(`/api/parcel-orders/${id}/cancel`),
        sendParcelOffer: (parcelOrderId, body) => post(`/api/parcel-orders/${parcelOrderId}/offers`, body),
        parcelOffers: (parcelOrderId, params) =>
            apiRequest(query(`/api/parcel-orders/${parcelOrderId}/offers`, params)),
        myParcelOffers: (params) => apiRequest(query('/api/my/parcel-offers', params)),
        getParcelOffer: (id) => apiRequest(`/api/parcel-offers/${id}`),
        acceptParcelOffer: (id) => post(`/api/parcel-offers/${id}/accept`),
        withdrawParcelOffer: (id) => post(`/api/parcel-offers/${id}/withdraw`),
        parcelOfferContacts: (id) => apiRequest(`/api/parcel-offers/${id}/contacts`),
        completeParcelOrder: (id) => post(`/api/parcel-orders/${id}/complete`),

        searchRideRequests: (params) => apiRequest(query('/api/ride-requests', params)),
        getRideRequest: (id) => apiRequest(`/api/ride-requests/${id}`),
        createRideRequest: (body) => post('/api/ride-requests', body),
        myRideRequests: (params) => apiRequest(query('/api/my/ride-requests', params)),
        cancelRideRequest: (id) => post(`/api/ride-requests/${id}/cancel`),

        sendPassengerRequest: (tripId) => post(`/api/trips/${tripId}/passenger-requests`),
        tripPassengerRequests: (tripId, params) =>
            apiRequest(query(`/api/trips/${tripId}/passenger-requests`, params)),
        myPassengerRequests: (params) => apiRequest(query('/api/my/passenger-requests', params)),
        confirmPassenger: (id) => post(`/api/passenger-requests/${id}/confirm`),
        rejectPassenger: (id) => post(`/api/passenger-requests/${id}/reject`),
        cancelPassenger: (id) => post(`/api/passenger-requests/${id}/cancel`),
        passengerContacts: (id) => apiRequest(`/api/passenger-requests/${id}/contacts`),

        sendParcelRequest: (tripId, description) =>
            post(`/api/trips/${tripId}/parcel-requests`, { description }),
        tripParcelRequests: (tripId, params) =>
            apiRequest(query(`/api/trips/${tripId}/parcel-requests`, params)),
        myParcelRequests: (params) => apiRequest(query('/api/my/parcel-requests', params)),
        quoteParcel: (id, price) => post(`/api/parcel-requests/${id}/quote`, { price }),
        acceptParcel: (id) => post(`/api/parcel-requests/${id}/accept`),
        rejectParcel: (id) => post(`/api/parcel-requests/${id}/reject`),
        cancelParcel: (id) => post(`/api/parcel-requests/${id}/cancel`),
        parcelContacts: (id) => apiRequest(`/api/parcel-requests/${id}/contacts`),

        sendOffer: (cargoId, body) => post(`/api/cargo-requests/${cargoId}/offers`, body),
        cargoOffers: (cargoId, params) => apiRequest(query(`/api/cargo-requests/${cargoId}/offers`, params)),
        myCargoOffers: (params) => apiRequest(query('/api/my/cargo-offers', params)),
        acceptOffer: (id) => post(`/api/cargo-offers/${id}/accept`),
        withdrawOffer: (id) => post(`/api/cargo-offers/${id}/withdraw`),
        offerContacts: (id) => apiRequest(`/api/cargo-offers/${id}/contacts`),

        sendRideOffer: (rideRequestId, body) => post(`/api/ride-requests/${rideRequestId}/offers`, body),

        rideOffers: (rideRequestId, params) =>
            apiRequest(query(`/api/ride-requests/${rideRequestId}/offers`, params)),

        myRideOffers: (params) => apiRequest(query('/api/my/ride-offers', params)),

        getRideOffer: (id) => apiRequest(`/api/ride-offers/${id}`),

        acceptRideOffer: (id) => post(`/api/ride-offers/${id}/accept`),

        withdrawRideOffer: (id) => post(`/api/ride-offers/${id}/withdraw`),

        rideRequestContacts: (id) => apiRequest(`/api/ride-requests/${id}/contacts`),

        completeRideRequest: (id) => post(`/api/ride-requests/${id}/complete`),
    };

    return serverServices;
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
