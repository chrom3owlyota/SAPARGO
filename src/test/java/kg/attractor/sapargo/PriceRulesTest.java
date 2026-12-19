package kg.attractor.sapargo;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.validation.PricedRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PriceRulesTest {
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static boolean invalid(PricedRequest request, String field) {
        return VALIDATOR.validate(request).stream().anyMatch(error -> field.equals(error.getPropertyPath().toString()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.5", "1500.50", "1", "20000", "20001", "300000", "300001", "9999999999"})
    void checksEveryPriceAgainstItsOwnLimit(String input) {
        var value = new BigDecimal(input);
        boolean small = !List.of("1", "20000").contains(input);
        boolean large = small && !List.of("20001", "300000").contains(input);
        assertEquals(small, invalid(new PriceRequest(value), "price"));
        assertEquals(small, invalid(new RideOfferCreateRequest(value, null), "price"));
        assertEquals(small, invalid(new ParcelOfferCreateRequest(value, null, null), "price"));
        assertEquals(large, invalid(new CargoOfferCreateRequest(value, null), "price"));
        assertEquals(small, invalid(new ConfirmSeatRequest(value), "agreedPrice"));
        assertEquals(large, invalid(new AcceptTransportRequest(value), "agreedPrice"));
        var trip = JSON.readValue("""
                {"offeredSeats":2,"allowsParcels":true,"allowsBaggage":false,"pricePerPassenger":%1$s,"parcelPrice":%1$s}
                """.formatted(input), TripCreateRequest.class);
        assertEquals(small, invalid(trip, "pricePerPassenger"));
        assertEquals(small, invalid(trip, "parcelPrice"));
        String budget = "{\"budget\":" + input + "}";
        assertEquals(small, invalid(JSON.readValue(budget, ParcelOrderCreateRequest.class), "budget"));
        assertEquals(large, invalid(JSON.readValue(budget, AnimalRequestCreateRequest.class), "budget"));
        assertEquals(large, invalid(JSON.readValue(budget, CargoRequestCreateRequest.class), "budget"));
        assertEquals(small, invalid(JSON.readValue("{\"desiredPrice\":" + input + "}", RideRequestCreateRequest.class), "desiredPrice"));
        assertEquals(large, invalid(JSON.readValue("{\"priceUnit\":\"PER_HOUR\",\"price\":" + input + "}",
                FreeTransportCreateRequest.class), "price"));
    }

    @Test
    void requiresExplicitNegotiationAndRejectsConflictingAmounts() {
        for (var type : List.of(ParcelOrderCreateRequest.class, CargoRequestCreateRequest.class,
                AnimalRequestCreateRequest.class, RideRequestCreateRequest.class)) {
            String field = type.equals(RideRequestCreateRequest.class) ? "desiredPrice" : "budget";
            assertTrue(invalid(JSON.readValue("{}", type), field));
            assertFalse(invalid(JSON.readValue("{\"priceNegotiable\":true}", type), field));
            assertTrue(invalid(JSON.readValue("{\"priceNegotiable\":true,\"" + field + "\":700}", type), field));
        }
        String trip = "{\"offeredSeats\":2,\"allowsParcels\":true,\"allowsBaggage\":true,";
        var seat = JSON.readValue(trip + "\"priceNegotiable\":true}", TripCreateRequest.class);
        assertFalse(invalid(seat, "pricePerPassenger"));
        assertTrue(invalid(seat, "parcelPrice"));
        var parcel = JSON.readValue(trip + "\"parcelPriceNegotiable\":true}", TripCreateRequest.class);
        assertTrue(invalid(parcel, "pricePerPassenger"));
        assertFalse(invalid(parcel, "parcelPrice"));
        assertTrue(invalid(new PriceRequest(null), "price"));
        assertTrue(invalid(new CargoOfferCreateRequest(null, null), "price"));
        assertTrue(invalid(new ParcelOfferCreateRequest(null, null, null), "price"));
        assertTrue(invalid(new RideOfferCreateRequest(null, null), "price"));
    }
}
