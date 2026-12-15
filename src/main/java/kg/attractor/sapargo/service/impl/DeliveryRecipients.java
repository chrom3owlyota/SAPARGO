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

public final class DeliveryRecipients {
    private static final String NAME_JOINERS = "-'’\u2010\u2011";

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
            if (!isValidName(name)) throw invalid("recipient.name", "invalid");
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

    private static boolean isValidName(String name) {
        boolean inWord = false;
        boolean inSpaces = false;
        for (int i = 0; i < name.length(); ) {
            int c = name.codePointAt(i);
            i += Character.charCount(c);
            if (Character.isLetter(c)) {
                inWord = true;
                inSpaces = false;
            } else if (isMark(c)) {
                if (!inWord) return false;
            } else if (Character.getType(c) == Character.SPACE_SEPARATOR) {
                if (!inWord && !inSpaces) return false;
                inWord = false;
                inSpaces = true;
            } else if (NAME_JOINERS.indexOf(c) >= 0) {
                if (!inWord) return false;
                inWord = false;
            } else {
                return false;
            }
        }
        return inWord;
    }

    private static boolean isMark(int c) {
        int type = Character.getType(c);
        return type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK
                || type == Character.COMBINING_SPACING_MARK;
    }

    private static ApiException invalid(String field, String code) {
        return new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of(field, code));
    }
}
