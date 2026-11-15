package kg.attractor.sapargo.dto;

import java.util.UUID;

public record TransportContactsResponse(
        Contact client,
        Contact driver,
        String licensePlate,
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        AnimalRecipientResponse recipient
) {
    public TransportContactsResponse(Contact client, Contact driver, String licensePlate) {
        this(client, driver, licensePlate, null);
    }
    public record Contact(UUID id, String name, String phone,
                          @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
                          String telegramContact) {
        public Contact(UUID id, String name, String phone) { this(id, name, phone, null); }
    }
}
