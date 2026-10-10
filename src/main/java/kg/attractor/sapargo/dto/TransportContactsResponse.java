package kg.attractor.sapargo.dto;

import java.util.UUID;

public record TransportContactsResponse(
        Contact client,
        Contact driver,
        String licensePlate
) {
    public record Contact(UUID id, String name, String phone) {
    }
}