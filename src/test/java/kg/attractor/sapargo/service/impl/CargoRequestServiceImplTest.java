package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.CargoRequestCreateRequest;
import kg.attractor.sapargo.dto.CargoRequestSearchRequest;
import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CargoRequestServiceImplTest {

    @Mock
    private CargoRequestRepository cargoRequestRepository;

    @Mock
    private UserService userService;

    private CargoRequestServiceImpl cargoRequestService;

    private User client;
    private CargoRequestCreateRequest request;

    @BeforeEach
    void setUp() {
        cargoRequestService = new CargoRequestServiceImpl(
                cargoRequestRepository,
                userService
        );

        Role clientRole = new Role();
        clientRole.setId(UUID.randomUUID());
        clientRole.setRoleName(RoleName.CLIENT);

        client = new User();
        client.setId(UUID.randomUUID());
        client.setPhone("+996555123456");
        client.addRole(clientRole);

        request = new CargoRequestCreateRequest(
                new LocationRequest(
                        "Бишкек",
                        new BigDecimal("42.87"),
                        new BigDecimal("74.59"),
                        "bishkek",
                        "Бишкек"
                ),
                new LocationRequest(
                        "Нарын",
                        new BigDecimal("41.43"),
                        new BigDecimal("76.00"),
                        "naryn",
                        "Нарын"
                ),
                OffsetDateTime.now().plusDays(2),
                "Строительные материалы",
                VehicleType.PORTER,
                new BigDecimal("500"),
                "100 x 50 x 40 см",
                new BigDecimal("5000"),
                "Доставить аккуратно"
        );
    }

    @Test
    void shouldCreateCargoRequestForClient() {
        when(userService.getCurrentUser()).thenReturn(client);
        when(cargoRequestRepository.save(any(CargoRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CargoRequest result = cargoRequestService.create(request);

        assertNotNull(result);
        assertEquals(client, result.getClient());
        assertEquals("Бишкек", result.getFrom().getLabel());
        assertEquals("Нарын", result.getTo().getLabel());
        assertEquals(VehicleType.PORTER, result.getVehicleType());
        assertEquals(new BigDecimal("500"), result.getWeightKg());
        assertEquals(new BigDecimal("5000"), result.getBudget());

        ArgumentCaptor<CargoRequest> captor =
                ArgumentCaptor.forClass(CargoRequest.class);

        verify(cargoRequestRepository).save(captor.capture());
        assertEquals(client, captor.getValue().getClient());
    }

    @Test
    void shouldRejectUserWithoutClientRole() {
        Role driverRole = new Role();
        driverRole.setId(UUID.randomUUID());
        driverRole.setRoleName(RoleName.DRIVER);

        User driver = new User();
        driver.setId(UUID.randomUUID());
        driver.setPhone("+996555123456");
        driver.addRole(driverRole);

        when(userService.getCurrentUser()).thenReturn(driver);

        ApiException exception = assertThrows(
                ApiException.class,
                () -> cargoRequestService.create(request)
        );

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatus());
        verify(cargoRequestRepository, never())
                .save(any(CargoRequest.class));
    }


    @Test
    void shouldRejectClientWithoutPhone() {
        client.setPhone(null);

        when(userService.getCurrentUser()).thenReturn(client);

        ApiException exception = assertThrows(
                ApiException.class,
                () -> cargoRequestService.create(request)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        assertEquals("required", exception.getFields().get("phone"));

        verify(cargoRequestRepository, never())
                .save(any(CargoRequest.class));
    }

    @Test
    void searchShouldUseRouteDateAndVehicleType() {
        LocalDate date = LocalDate.now().plusDays(3);

        CargoRequestSearchRequest searchRequest =
                new CargoRequestSearchRequest(
                        "bishkek",
                        "naryn",
                        date,
                        VehicleType.PORTER
                );

        when(cargoRequestRepository.searchByRouteDateAndVehicleType(
                any(CargoRequestStatus.class),
                any(OffsetDateTime.class),
                any(OffsetDateTime.class),
                eq("bishkek"),
                eq("naryn"),
                eq(VehicleType.PORTER),
                any(Pageable.class)
        )).thenReturn(List.of());

        List<CargoRequest> result =
                cargoRequestService.search(searchRequest);

        assertNotNull(result);
        assertTrue(result.isEmpty());

        verify(cargoRequestRepository).searchByRouteDateAndVehicleType(
                eq(CargoRequestStatus.OPEN),
                any(OffsetDateTime.class),
                any(OffsetDateTime.class),
                eq("bishkek"),
                eq("naryn"),
                eq(VehicleType.PORTER),
                any(Pageable.class)
        );
    }

    @Test
    void searchShouldNotQueryRepositoryWhenDepartureDateIsInThePast() {
        CargoRequestSearchRequest searchRequest =
                new CargoRequestSearchRequest(
                        "bishkek",
                        "naryn",
                        LocalDate.now().minusDays(1),
                        VehicleType.PORTER
                );

        List<CargoRequest> result =
                cargoRequestService.search(searchRequest);

        assertTrue(result.isEmpty());

        verifyNoInteractions(cargoRequestRepository);
    }

    @Test
    void findMyRequestsShouldReturnOnlyCurrentClientsRequests() {
        CargoRequest ownRequest = new CargoRequest();
        ownRequest.setClient(client);

        User anotherClient = new User();
        anotherClient.setId(UUID.randomUUID());

        CargoRequest anotherRequest = new CargoRequest();
        anotherRequest.setClient(anotherClient);

        when(userService.getCurrentUser()).thenReturn(client);
        when(cargoRequestRepository
                .findAllByClient_IdOrderByDepartureAtAsc(client.getId()))
                .thenReturn(List.of(ownRequest));

        List<CargoRequest> result = cargoRequestService.findMyRequests();

        assertEquals(1, result.size());
        assertSame(ownRequest, result.get(0));
        assertEquals(client, result.get(0).getClient());

        verify(cargoRequestRepository)
                .findAllByClient_IdOrderByDepartureAtAsc(client.getId());
    }

}
