package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.ParcelOrderCreateRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.repository.ParcelOrderRepository;
import kg.attractor.sapargo.service.CatalogService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ParcelOrderServiceImplTest {
    @Mock ParcelOrderRepository orders;
    @Mock UserService users;
    @Mock RestrictionService restrictions;
    @Mock CatalogService catalog;
    private ParcelOrderServiceImpl service;
    private User sender;

    @BeforeEach
    void setup() {
        service = new ParcelOrderServiceImpl(orders, users, restrictions, catalog);
        lenient().when(catalog.requireActive(any(), any(), any())).thenAnswer(call -> call.getArgument(1));
        sender = new User();
        sender.setId(UUID.randomUUID());
        sender.setName("Sender");
        sender.setPhone("+996700123456");
    }

    @Test
    void rejectsElapsedTimeTodayButKeepsDateOnlyCompatibility() {
        when(users.getCurrentUser()).thenReturn(sender);
        var base = request(today());
        var elapsed = new ParcelOrderCreateRequest(base.from(), base.to(), base.category(), base.description(),
                base.weightKg(), base.dimensions(), base.date(), base.budget(), null, null, null, LocalTime.MIDNIGHT);
        var error = assertThrows(ApiException.class, () -> service.create(elapsed));
        assertEquals("must_be_future", error.getFieldErrors().get("time"));
        verifyNoInteractions(orders);
    }

    private ParcelOrderCreateRequest request(LocalDate date) {
        var location = new LocationRequest(" Бишкек ", BigDecimal.ZERO, BigDecimal.ZERO,
                " kg:bishkek ", " Бишкек ");
        var destination = new LocationRequest(" Токмок ", BigDecimal.ONE, BigDecimal.ONE,
                " kg:tokmok ", " Токмок ");
        return new ParcelOrderCreateRequest(location, destination, "CLOTHES",
                " Одежда ", new BigDecimal("3"), " ", date, BigDecimal.ONE);
    }

    private static LocalDate today() {
        return LocalDate.now(OfferMapper.BISHKEK);
    }
}
