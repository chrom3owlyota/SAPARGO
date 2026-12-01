package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.*;

import java.util.UUID;

public interface ParcelOfferService {
    ParcelOfferResponse create(UUID parcelOrderId, ParcelOfferCreateRequest request);
    PageResponse<ParcelOfferResponse> findByParcelOrder(UUID parcelOrderId, int page, int size);
    PageResponse<ParcelOfferResponse> findMine(MyScope scope, int page, int size);
    ParcelOfferResponse findById(UUID id);
    ParcelOfferResponse accept(UUID id);
    ParcelOfferResponse withdraw(UUID id);
    ParcelOfferResponse reject(UUID id);
    ParcelOfferResponse complete(UUID parcelOrderId);
    TransportContactsResponse getContacts(UUID id);
}
