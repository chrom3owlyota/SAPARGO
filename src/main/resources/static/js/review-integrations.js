export const reviewIntegrations = {
    parcelOffer: null,
    rideOffer: null,
    freeTransportRequest: null
};

export function getReviewIntegration(type) {
    const integration = reviewIntegrations[type];
    return integration && typeof integration.loadReview === 'function' && typeof integration.createReview === 'function'
        ? integration : null;
}
