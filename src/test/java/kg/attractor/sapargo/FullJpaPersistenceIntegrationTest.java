package kg.attractor.sapargo;

import kg.attractor.sapargo.models.CargoOffer;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.ParcelRequest;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.CargoOfferStatus;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.ParcelRequestStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.CargoOfferRepository;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.repository.ParcelRequestRepository;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.TripRepository;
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
@Transactional
class FullJpaPersistenceIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private TripRepository tripRepository;

    @Autowired
    private ParcelRequestRepository parcelRequestRepository;

    @Autowired
    private CargoRequestRepository cargoRequestRepository;

    @Autowired
    private CargoOfferRepository cargoOfferRepository;

    @Test
    void shouldPersistAndReadFullJpaModelGraph() {
        Role clientRole = roleRepository.findByRoleName(RoleName.CLIENT)
                .orElseThrow();

        Role driverRole = roleRepository.findByRoleName(RoleName.DRIVER)
                .orElseThrow();

        User client = createUser(
                "Full Test Client",
                "full-client-" + UUID.randomUUID() + "@example.com",
                clientRole
        );

        User driver = createUser(
                "Full Test Driver",
                "full-driver-" + UUID.randomUUID() + "@example.com",
                driverRole
        );

        client = userRepository.saveAndFlush(client);
        driver = userRepository.saveAndFlush(driver);

        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(driver);
        vehicle.setType(VehicleType.CAR);
        vehicle.setBrand("Toyota");
        vehicle.setModel("Camry");
        vehicle.setLicensePlate(
                "FULL-" + UUID.randomUUID().toString().substring(0, 8)
        );
        vehicle.setColor("White");
        vehicle.setPassengerCapacity(4);
        vehicle.setLoadCapacityKg(BigDecimal.valueOf(500));

        vehicle = vehicleRepository.saveAndFlush(vehicle);

        Location from = createLocation("Bishkek");
        Location to = createLocation("Osh");

        Trip trip = new Trip();
        trip.setDriver(driver);
        trip.setVehicle(vehicle);
        trip.setFrom(from);
        trip.setTo(to);
        trip.setDepartureAt(OffsetDateTime.now().plusDays(1));
        trip.setOfferedSeats(3);
        trip.setAllowsParcels(true);
        trip.setAllowsBaggage(true);
        trip.setPricePerPassenger(BigDecimal.valueOf(500));
        trip.setStatus(TripStatus.PUBLISHED);

        trip = tripRepository.saveAndFlush(trip);

        ParcelRequest parcelRequest = new ParcelRequest();
        parcelRequest.setTrip(trip);
        parcelRequest.setSender(client);
        parcelRequest.setDescription("Full JPA test parcel");

        parcelRequest = parcelRequestRepository.saveAndFlush(parcelRequest);

        CargoRequest cargoRequest = new CargoRequest();
        cargoRequest.setClient(client);
        cargoRequest.setFrom(createLocation("Bishkek"));
        cargoRequest.setTo(createLocation("Osh"));
        cargoRequest.setDepartureAt(OffsetDateTime.now().plusDays(2));
        cargoRequest.setCargoType("Furniture");
        cargoRequest.setVehicleType(VehicleType.PORTER);
        cargoRequest.setWeightKg(BigDecimal.valueOf(100.500));
        cargoRequest.setDimensions("2 x 1 x 1 m");
        cargoRequest.setBudget(BigDecimal.valueOf(5000));
        cargoRequest.setComment("Full JPA test cargo");

        cargoRequest = cargoRequestRepository.saveAndFlush(cargoRequest);

        CargoOffer cargoOffer = new CargoOffer();
        cargoOffer.setCargoRequest(cargoRequest);
        cargoOffer.setVehicle(vehicle);
        cargoOffer.setPrice(BigDecimal.valueOf(4500));
        cargoOffer.setComment("Full JPA test offer");
        cargoOffer.setStatus(CargoOfferStatus.PENDING);

        cargoOffer = cargoOfferRepository.saveAndFlush(cargoOffer);

        UUID clientId = client.getId();
        UUID driverId = driver.getId();
        UUID vehicleId = vehicle.getId();
        UUID tripId = trip.getId();
        UUID parcelRequestId = parcelRequest.getId();
        UUID cargoRequestId = cargoRequest.getId();
        UUID cargoOfferId = cargoOffer.getId();

        User foundClient = userRepository.findById(clientId)
                .orElseThrow();

        User foundDriver = userRepository.findById(driverId)
                .orElseThrow();

        Vehicle foundVehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow();

        Trip foundTrip = tripRepository.findById(tripId)
                .orElseThrow();

        ParcelRequest foundParcelRequest =
                parcelRequestRepository.findById(parcelRequestId)
                        .orElseThrow();

        CargoRequest foundCargoRequest =
                cargoRequestRepository.findById(cargoRequestId)
                        .orElseThrow();

        CargoOffer foundCargoOffer =
                cargoOfferRepository.findById(cargoOfferId)
                        .orElseThrow();

        assertNotNull(foundClient.getId());
        assertEquals(
                RoleName.CLIENT,
                foundClient.getRoles().get(0).getRoleName()
        );

        assertNotNull(foundDriver.getId());
        assertEquals(
                RoleName.DRIVER,
                foundDriver.getRoles().get(0).getRoleName()
        );

        assertEquals(
                driverId,
                foundVehicle.getOwner().getId()
        );

        assertEquals(
                driverId,
                foundTrip.getDriver().getId()
        );

        assertEquals(
                vehicleId,
                foundTrip.getVehicle().getId()
        );

        assertEquals(
                TripStatus.PUBLISHED,
                foundTrip.getStatus()
        );

        assertEquals(
                tripId,
                foundParcelRequest.getTrip().getId()
        );

        assertEquals(
                clientId,
                foundParcelRequest.getSender().getId()
        );

        assertEquals(
                ParcelRequestStatus.WAITING_PRICE,
                foundParcelRequest.getStatus()
        );

        assertEquals(
                clientId,
                foundCargoRequest.getClient().getId()
        );

        assertEquals(
                CargoRequestStatus.OPEN,
                foundCargoRequest.getStatus()
        );

        assertEquals(
                cargoRequestId,
                foundCargoOffer.getCargoRequest().getId()
        );

        assertEquals(
                vehicleId,
                foundCargoOffer.getVehicle().getId()
        );

        assertEquals(
                CargoOfferStatus.PENDING,
                foundCargoOffer.getStatus()
        );
    }

    private User createUser(
            String name,
            String email,
            Role role
    ) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPassword("test-password");
        user.setLanguage(Language.RU);
        user.addRole(role);

        return user;
    }

    private Location createLocation(String name) {
        Location location = new Location();
        location.setLabel(name);
        location.setLocalityKey(name.toLowerCase());
        location.setLocalityName(name);
        location.setLatitude(BigDecimal.valueOf(42.87));
        location.setLongitude(BigDecimal.valueOf(74.60));

        return location;
    }
}