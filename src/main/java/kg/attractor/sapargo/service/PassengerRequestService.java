package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.*;
import java.math.BigDecimal;
import java.util.UUID;

public interface PassengerRequestService {
    PassengerRequestResponse create(UUID tripId);
    PageResponse<PassengerRequestResponse> findByTrip(UUID tripId, int page, int size);
    PageResponse<PassengerRequestResponse> findMine(MyScope scope, int page, int size);
    PassengerRequestResponse findById(UUID id);
    PassengerRequestResponse confirm(UUID id);
    PassengerRequestResponse confirm(UUID id, BigDecimal agreedPrice);
    PassengerRequestResponse reject(UUID id);
    PassengerRequestResponse cancel(UUID id);
    TransportContactsResponse getContacts(UUID id);
}
