package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import kg.attractor.sapargo.models.enums.ContactMethod;
import java.util.UUID;

public record TransportContactsResponse(
        Contact client,
        Contact driver,
        String licensePlate,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        AnimalRecipientResponse recipient
) {
    public TransportContactsResponse(Contact client, Contact driver, String licensePlate) {
        this(client, driver, licensePlate, null);
    }
    public TransportContactsResponse withClientPreference(ContactMethod method, String telegram) {
        return new TransportContactsResponse(client.withPreference(method, telegram), driver, licensePlate, recipient);
    }

    public TransportContactsResponse withDriverPreference(ContactMethod method, String telegram) {
        return new TransportContactsResponse(client, driver.withPreference(method, telegram), licensePlate, recipient);
    }

    public record Contact(UUID id, String name, String phone,
                          @JsonInclude(JsonInclude.Include.NON_NULL) String telegramContact,
                          @JsonInclude(JsonInclude.Include.NON_NULL) ContactMethod contactMethod) {
        public Contact(UUID id, String name, String phone) {
            this(id, name, phone, null, null);
        }

        private Contact withPreference(ContactMethod method, String telegram) {
            return new Contact(id, name, phone, telegram, method);
        }
    }
}
