package kg.attractor.sapargo.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TripMatchesResponse(
        UUID tripId,
        LocalDate dateFrom,
        LocalDate dateTo,
        int availableSeats,
        List<RideRequestResponse> rideRequests,
        List<ParcelOrderResponse> parcelOrders,
        List<CargoRequestResponse> cargoRequests
) {
}
