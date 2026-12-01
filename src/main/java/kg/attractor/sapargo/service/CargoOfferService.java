package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.CargoOfferCreateRequest;
import kg.attractor.sapargo.dto.CargoOfferResponse;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.TransportContactsResponse;

import java.util.UUID;

public interface CargoOfferService {
    CargoOfferResponse create(UUID cargoRequestId, CargoOfferCreateRequest request);

    PageResponse<CargoOfferResponse> findByCargoRequest(UUID cargoRequestId, int page, int size);

    PageResponse<CargoOfferResponse> findMine(MyScope scope, int page, int size);

    CargoOfferResponse findById(UUID id);

    CargoOfferResponse accept(UUID id);

    CargoOfferResponse withdraw(UUID id);

    CargoOfferResponse reject(UUID id);

    TransportContactsResponse getContacts(UUID id);
}