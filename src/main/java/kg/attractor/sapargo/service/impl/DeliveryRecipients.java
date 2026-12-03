package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AnimalRecipientRequest;
import kg.attractor.sapargo.dto.AnimalRecipientResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.DeliveryRecipient;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.AnimalRecipientType;
import kg.attractor.sapargo.validation.AccountRules;
import kg.attractor.sapargo.validation.PhoneNumbers;
import org.springframework.http.HttpStatus;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

public final class DeliveryRecipients {
    private static final Pattern RECIPIENT_NAME = Pattern.compile(
            "\\p{L}[\\p{L}\\p{M}]*(?:(?:\\p{Zs}+|[-'’\\u2010\\u2011])\\p{L}[\\p{L}\\p{M}]*)*");

    private DeliveryRecipients() {}

    public static DeliveryRecipient create(User sender, AnimalRecipientRequest input) {
        var value = input == null ? new AnimalRecipientRequest(AnimalRecipientType.SENDER, null, null, null, null) : input;
        if (value.type() == null) throw invalid("recipient.type", "required");
        String comment = OfferMapper.trimToNull(value.handoverComment());
        if (comment != null && comment.length() > 1000) throw invalid("recipient.handoverComment", "too_long");
        DeliveryRecipient recipient = new DeliveryRecipient();
        recipient.setType(value.type());
        recipient.setHandoverComment(comment);
        if (value.type() == AnimalRecipientType.SENDER) {
            recipient.setName(sender.getName());
            recipient.setPhone(sender.getPhone());
        } else {
            String name = AccountRules.normalizeName(value.name());
            if (name == null || name.isEmpty()) throw invalid("recipient.name", "required");
            if (name.length() > 100) throw invalid("recipient.name", "too_long");
            if (!RECIPIENT_NAME.matcher(name).matches()) throw invalid("recipient.name", "invalid");
            recipient.setName(name);
            try { recipient.setPhone(PhoneNumbers.normalize(value.phoneCountry(), value.phone(), false)); }
            catch (ApiException exception) {
                Map<String, String> errors = new LinkedHashMap<>();
                exception.getFieldErrors().forEach((field, error) -> errors.put("recipient." + field, error));
                throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", errors);
            }
        }
        return recipient;
    }

    public static AnimalRecipientResponse view(DeliveryRecipient value, boolean editable) {
        return value == null ? new AnimalRecipientResponse(null, null, null, null, editable)
                : new AnimalRecipientResponse(value.getType(), value.getName(), value.getPhone(), value.getHandoverComment(), editable);
    }

    private static ApiException invalid(String field, String code) {
        return new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of(field, code));
    }
}
