package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import kg.attractor.sapargo.validation.AccountRules;

@Schema(description = "Ограничения, действующие при регистрации и при изменении данных аккаунта.")
public record AccountRulesResponse(
        @Schema(example = "" + AccountRules.NAME_MIN_LENGTH) int nameMinLength,
        @Schema(example = "" + AccountRules.NAME_MAX_LENGTH) int nameMaxLength,
        @Schema(example = "" + AccountRules.PASSWORD_MIN_LENGTH) int passwordMinLength,
        @Schema(example = "" + AccountRules.PASSWORD_MAX_LENGTH) int passwordMaxLength,
        @Schema(example = "" + AccountRules.PASSWORD_MAX_UTF8_BYTES) int passwordMaxUtf8Bytes) {
    public static AccountRulesResponse current() {
        return new AccountRulesResponse(AccountRules.NAME_MIN_LENGTH, AccountRules.NAME_MAX_LENGTH,
                AccountRules.PASSWORD_MIN_LENGTH, AccountRules.PASSWORD_MAX_LENGTH,
                AccountRules.PASSWORD_MAX_UTF8_BYTES);
    }
}
