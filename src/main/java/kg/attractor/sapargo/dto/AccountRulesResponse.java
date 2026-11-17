package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.validation.AccountRules;

public record AccountRulesResponse(int nameMinLength, int nameMaxLength,
                                   int passwordMinLength, int passwordMaxLength,
                                   int passwordMaxUtf8Bytes) {
    public static AccountRulesResponse current() {
        return new AccountRulesResponse(AccountRules.NAME_MIN_LENGTH, AccountRules.NAME_MAX_LENGTH,
                AccountRules.PASSWORD_MIN_LENGTH, AccountRules.PASSWORD_MAX_LENGTH,
                AccountRules.PASSWORD_MAX_UTF8_BYTES);
    }
}
