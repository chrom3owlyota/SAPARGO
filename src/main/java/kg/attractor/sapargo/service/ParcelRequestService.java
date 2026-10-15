package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ParcelCreateRequest;
import kg.attractor.sapargo.dto.ParcelRequestResponse;
import kg.attractor.sapargo.dto.PriceRequest;
import kg.attractor.sapargo.dto.TransportContactsResponse;

import java.util.UUID;

public interface ParcelRequestService {
    ParcelRequestResponse create(UUID tripId, ParcelCreateRequest request);

    PageResponse<ParcelRequestResponse> findByTrip(UUID tripId, int page, int size);

    PageResponse<ParcelRequestResponse> findMine(MyScope scope, int page, int size);

    ParcelRequestResponse findById(UUID id);

    ParcelRequestResponse quote(UUID id, PriceRequest request);

    ParcelRequestResponse accept(UUID id);

    ParcelRequestResponse reject(UUID id);

    ParcelRequestResponse cancel(UUID id);

    TransportContactsResponse getContacts(UUID id);
}