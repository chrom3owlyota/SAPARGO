package kg.attractor.sapargo.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidPrices.Validator.class)
public @interface ValidPrices {
    String message() default "invalid";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<ValidPrices, PricedRequest> {
        @Override
        public boolean isValid(PricedRequest request, ConstraintValidatorContext context) {
            if (request == null) return true;
            var prices = new PriceRules();
            request.checkPrices(prices);
            var errors = prices.errors();
            if (errors.isEmpty()) return true;
            context.disableDefaultConstraintViolation();
            errors.forEach((field, code) -> context.buildConstraintViolationWithTemplate(code)
                    .addPropertyNode(field).addConstraintViolation());
            return false;
        }
    }
}
