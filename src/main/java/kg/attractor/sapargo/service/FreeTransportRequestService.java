package kg.attractor.sapargo.service;

import java.math.BigDecimal;

import kg.attractor.sapargo.dto.*;

import java.util.UUID;

public interface FreeTransportRequestService {
    FreeTransportRequestResponse create(UUID transportId, FreeTransportRequestCreateRequest request);
    PageResponse<FreeTransportRequestResponse> findByTransport(UUID transportId, int page, int size);
    PageResponse<FreeTransportRequestResponse> findMine(MyScope scope, UUID transportId, int page, int size);
    FreeTransportRequestResponse accept(UUID id);
    FreeTransportRequestResponse accept(UUID id, BigDecimal agreedPrice);
    FreeTransportRequestResponse reject(UUID id);
    FreeTransportRequestResponse cancel(UUID id);
    FreeTransportRequestResponse complete(UUID id);
    FreeTransportRequestResponse complete(UUID id, BigDecimal totalPrice);
    TransportContactsResponse getContacts(UUID id);
}
