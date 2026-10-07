package kg.attractor.sapargo;

import kg.attractor.sapargo.models.CargoOffer;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.CargoOfferStatus;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.CargoOfferRepository;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class CargoStatusJpaIntegrationTest {

    @Autowired
    private CargoRequestRepository cargoRequestRepository;

    @Autowired
    private CargoOfferRepository cargoOfferRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Test
    @Transactional
    void shouldPersistCargoRequestAndOfferStatuses() {
        Role role = roleRepository.findByRoleName(RoleName.CLIENT)
                .orElseThrow();

        User client = createUser(
                "Cargo Test Client",
                "cargo-client-" + UUID.randomUUID() + "@example.com",
                role
        );

        User driver = createUser(
                "Cargo Test Driver",
                "cargo-driver-" + UUID.randomUUID() + "@example.com",
                role
        );

        client = userRepository.saveAndFlush(client);
        driver = userRepository.saveAndFlush(driver);

        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(driver);
        vehicle.setType(VehicleType.CAR);
        vehicle.setBrand("Test");
        vehicle.setModel("Car");
        vehicle.setLicensePlate(
                "CARGO-" + UUID.randomUUID().toString().substring(0, 8)
        );
        vehicle.setColor("White");
        vehicle.setPassengerCapacity(4);
        vehicle.setLoadCapacityKg(BigDecimal.valueOf(500));

        vehicle = vehicleRepository.saveAndFlush(vehicle);

        CargoRequest cargoRequest = new CargoRequest();
        cargoRequest.setClient(client);
        cargoRequest.setFrom(createLocation(
                "Bishkek",
                "bishkek",
                "Bishkek",
                42.8746,
                74.5698
        ));
        cargoRequest.setTo(createLocation(
                "Osh",
                "osh",
                "Osh",
                40.5139,
                72.8161
        ));
        cargoRequest.setDepartureAt(OffsetDateTime.now().plusDays(1));
        cargoRequest.setCargoType("Furniture");
        cargoRequest.setVehicleType(VehicleType.PORTER);
        cargoRequest.setWeightKg(BigDecimal.valueOf(100.500));
        cargoRequest.setDimensions("2 x 1 x 1 m");
        cargoRequest.setBudget(BigDecimal.valueOf(5000));
        cargoRequest.setComment("Test cargo");

        CargoRequest savedRequest =
                cargoRequestRepository.saveAndFlush(cargoRequest);

        assertNotNull(savedRequest.getId());
        assertEquals(
                CargoRequestStatus.OPEN,
                savedRequest.getStatus()
        );

        CargoOffer offer = new CargoOffer();
        offer.setCargoRequest(savedRequest);
        offer.setVehicle(vehicle);
        offer.setPrice(BigDecimal.valueOf(4500));
        offer.setComment("Test offer");

        CargoOffer savedOffer =
                cargoOfferRepository.saveAndFlush(offer);

        assertNotNull(savedOffer.getId());
        assertEquals(
                CargoOfferStatus.PENDING,
                savedOffer.getStatus()
        );

        savedRequest.setStatus(CargoRequestStatus.DRIVER_SELECTED);
        cargoRequestRepository.saveAndFlush(savedRequest);

        savedOffer.setStatus(CargoOfferStatus.NOT_SELECTED);
        cargoOfferRepository.saveAndFlush(savedOffer);

        assertEquals(
                CargoRequestStatus.DRIVER_SELECTED,
                savedRequest.getStatus()
        );

        assertEquals(
                CargoOfferStatus.NOT_SELECTED,
                savedOffer.getStatus()
        );

        savedOffer.setStatus(CargoOfferStatus.WITHDRAWN);
        cargoOfferRepository.saveAndFlush(savedOffer);

        assertEquals(
                CargoOfferStatus.WITHDRAWN,
                savedOffer.getStatus()
        );
    }

    private User createUser(String name, String email, Role role) {
        User user = new User();

        user.setName(name);
        user.setEmail(email);
        user.setPassword("test-password");
        user.setLanguage(Language.RU);
        user.addRole(role);

        return user;
    }

    private Location createLocation(
            String label,
            String localityKey,
            String localityName,
            double latitude,
            double longitude
    ) {
        Location location = new Location();

        location.setLabel(label);
        location.setLocalityKey(localityKey);
        location.setLocalityName(localityName);
        location.setLatitude(BigDecimal.valueOf(latitude));
        location.setLongitude(BigDecimal.valueOf(longitude));

        return location;
    }
}