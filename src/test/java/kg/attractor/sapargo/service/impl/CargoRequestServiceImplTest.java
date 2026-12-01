package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AnimalRequestCreateRequest;
import kg.attractor.sapargo.dto.CargoRequestCreateRequest;
import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.ItemSize;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.CatalogKind;
import kg.attractor.sapargo.models.enums.CatalogUsage;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.service.CatalogService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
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

    @Mock
    private RestrictionService restrictionService;

    @Mock
    private CatalogService catalogService;

    private CargoRequestServiceImpl cargoRequestService;

    private User client;
    private CargoRequestCreateRequest request;

    @BeforeEach
    void setUp() {
        cargoRequestService = new CargoRequestServiceImpl(
                cargoRequestRepository,
                userService,
                restrictionService,
                catalogService
        );
        lenient().when(catalogService.requireApplicable(any(), any(), any(), any()))
                .thenAnswer(call -> call.getArgument(1));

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
                OffsetDateTime.now(java.time.ZoneOffset.ofHours(6)).plusDays(2),
                "Строительные материалы",
                "PORTER",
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
        assertEquals("PORTER", result.getVehicleType());
        assertEquals(new BigDecimal("500.000"), result.getWeightKg());
        assertEquals(new BigDecimal("5000.00"), result.getBudget());

        ArgumentCaptor<CargoRequest> captor =
                ArgumentCaptor.forClass(CargoRequest.class);

        verify(cargoRequestRepository).save(captor.capture());
        assertEquals(client, captor.getValue().getClient());
    }

    @Test
    void centimetresStoreExactlyInMetresAndRespectExistingLimits() {
        when(userService.getCurrentUser()).thenReturn(client);
        when(cargoRequestRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        var input = centimetres("250.5", "120", "80");
        var result = cargoRequestService.create(input);
        assertEquals(new BigDecimal("2.5050"), result.getLengthM());
        assertEquals(new BigDecimal("1.2000"), result.getWidthM());
        assertEquals(new BigDecimal("0.8000"), result.getHeightM());
        assertEquals("250.5 × 120 × 80 см", result.getDimensions());
        for (String side : java.util.List.of("0", "0.5", "3000.01"))
            assertEquals("out_of_range", assertThrows(ApiException.class,
                    () -> cargoRequestService.create(centimetres(side,"120","80"))).getFieldErrors().get("size.lengthCm"));
    }

    @Test
    void unrelatedEditPreservesOldNumericAndTextDimensions() {
        var previous = new CargoRequest(); previous.setId(UUID.randomUUID()); previous.setClient(client);
        previous.setLengthM(new BigDecimal("2.50")); previous.setWidthM(new BigDecimal("1.20")); previous.setHeightM(new BigDecimal("0.80"));
        previous.setDimensions("2,5 × 1,2 × 0,8 м — старое описание");
        when(cargoRequestRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var unchanged = new CargoRequestCreateRequest(request.from(),request.to(),request.departureAt(),request.cargoType(),request.vehicleType(),
                request.weightKg(),"",request.budget(),"New comment",0,null,null,null,null,null,new ItemSize(null,null,null),false,null,null);
        cargoRequestService.update(previous,unchanged);
        assertEquals(new BigDecimal("2.50"),previous.getLengthM());
        assertEquals("2,5 × 1,2 × 0,8 м — старое описание",previous.getDimensions());
        assertEquals("New comment",previous.getComment());
    }

    private CargoRequestCreateRequest centimetres(String length,String width,String height) {
        return new CargoRequestCreateRequest(request.from(),request.to(),request.departureAt(),request.cargoType(),request.vehicleType(),
                request.weightKg(),null,request.budget(),request.comment(),0,null,null,null,null,null,
                new ItemSize(new BigDecimal(length),new BigDecimal(width),new BigDecimal(height)),true,null,null);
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

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());


        verify(cargoRequestRepository, never())
                .save(any(CargoRequest.class));
    }
    @Test
    void shouldSaveLoaders() {
        when(userService.getCurrentUser()).thenReturn(client);
        when(cargoRequestRepository.save(any(CargoRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CargoRequest result = cargoRequestService.create(withLoaders(2));

        assertEquals(2, result.getLoaders());
    }

    @Test
    void shouldUseNoLoadersByDefault() {
        when(userService.getCurrentUser()).thenReturn(client);
        when(cargoRequestRepository.save(any(CargoRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CargoRequest result = cargoRequestService.create(request);

        assertEquals(0, result.getLoaders());
    }

    private CargoRequestCreateRequest withLoaders(Integer loaders) {
        return new CargoRequestCreateRequest(request.from(), request.to(), request.departureAt(),
                request.cargoType(), request.vehicleType(), request.weightKg(), request.dimensions(),
                request.budget(), request.comment(), loaders);
    }

    @Test
    void shouldSaveSeparateDimensionsAndReadableLabel() {
        when(userService.getCurrentUser()).thenReturn(client);
        when(cargoRequestRepository.save(any(CargoRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CargoRequest result = cargoRequestService.create(withSize(new BigDecimal("2.5"), new BigDecimal("1.20"),
                new BigDecimal("1")));

        assertEquals(new BigDecimal("2.50"), result.getLengthM());
        assertEquals(new BigDecimal("1.20"), result.getWidthM());
        assertEquals(new BigDecimal("1.00"), result.getHeightM());
        assertEquals("2.5 × 1.2 × 1 м", result.getDimensions());
    }

    @Test
    void shouldKeepTextDimensionsForOldClients() {
        when(userService.getCurrentUser()).thenReturn(client);
        when(cargoRequestRepository.save(any(CargoRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CargoRequest result = cargoRequestService.create(request);

        assertEquals("100 x 50 x 40 см", result.getDimensions());
        assertNull(result.getLengthM());
    }

    @Test
    void shouldRejectIncompleteOrInvalidDimensions() {
        when(userService.getCurrentUser()).thenReturn(client);

        ApiException exception = assertThrows(ApiException.class, () -> cargoRequestService.create(
                withSize(new BigDecimal("-1"), new BigDecimal("31"), null)));

        assertEquals("out_of_range", exception.getFieldErrors().get("lengthM"));
        assertEquals("out_of_range", exception.getFieldErrors().get("widthM"));
        assertEquals("required", exception.getFieldErrors().get("heightM"));
        verify(cargoRequestRepository, never()).save(any(CargoRequest.class));
    }

    @Test
    void shouldRejectTooPreciseDimensions() {
        when(userService.getCurrentUser()).thenReturn(client);

        ApiException exception = assertThrows(ApiException.class, () -> cargoRequestService.create(
                withSize(new BigDecimal("1.255"), BigDecimal.ONE, BigDecimal.ONE)));

        assertEquals("invalid_precision", exception.getFieldErrors().get("lengthM"));
    }

    @Test
    void shouldRequireDimensionsWhenNothingGiven() {
        when(userService.getCurrentUser()).thenReturn(client);
        CargoRequestCreateRequest empty = new CargoRequestCreateRequest(request.from(), request.to(),
                request.departureAt(), request.cargoType(), request.vehicleType(), request.weightKg(), " ",
                request.budget(), request.comment(), 0);

        ApiException exception = assertThrows(ApiException.class, () -> cargoRequestService.create(empty));

        assertEquals("required", exception.getFieldErrors().get("lengthM"));
        assertEquals("required", exception.getFieldErrors().get("widthM"));
        assertEquals("required", exception.getFieldErrors().get("heightM"));
    }

    private CargoRequestCreateRequest withSize(BigDecimal length, BigDecimal width, BigDecimal height) {
        return new CargoRequestCreateRequest(request.from(), request.to(), request.departureAt(),
                request.cargoType(), request.vehicleType(), request.weightKg(), null, request.budget(),
                request.comment(), 1, null, null, length, width, height);
    }

    @Test
    void shouldRejectPassengerVehicleForAnimals() {
        when(userService.getCurrentUser()).thenReturn(client);
        when(catalogService.requireApplicable(CatalogKind.VEHICLE_TYPE, "CAR", CatalogUsage.CARGO, "vehicleType"))
                .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                        java.util.Map.of("vehicleType", "invalid")));
        AnimalRequestCreateRequest animals = new AnimalRequestCreateRequest(request.from(), request.to(),
                request.departureAt(), "SHEEP", BigDecimal.ONE, "CAR", new BigDecimal("3000"), null);

        ApiException exception = assertThrows(ApiException.class, () -> cargoRequestService.createAnimals(animals));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        assertEquals("invalid", exception.getFieldErrors().get("vehicleType"));
        verify(cargoRequestRepository, never()).save(any(CargoRequest.class));
        verify(catalogService, never()).requireActive(any(), any(), any());
    }
}
