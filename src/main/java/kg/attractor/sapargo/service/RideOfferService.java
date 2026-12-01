package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.RideOfferCreateRequest;
import kg.attractor.sapargo.dto.RideOfferResponse;
import kg.attractor.sapargo.dto.TransportContactsResponse;

import java.util.UUID;

public interface RideOfferService {

    RideOfferResponse create(UUID rideRequestId, RideOfferCreateRequest request);

    PageResponse<RideOfferResponse> findByRideRequest(UUID rideRequestId, int page, int size);

    PageResponse<RideOfferResponse> findMine(MyScope scope, int page, int size);

    RideOfferResponse findById(UUID id);

    RideOfferResponse accept(UUID id);

    RideOfferResponse withdraw(UUID id);

    RideOfferResponse reject(UUID id);

    TransportContactsResponse getContacts(UUID rideRequestId);
}
