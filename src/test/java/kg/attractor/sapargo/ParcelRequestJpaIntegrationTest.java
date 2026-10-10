package kg.attractor.sapargo;

import jakarta.persistence.EntityManager;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.ParcelRequest;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.models.enums.VehicleType;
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
class ParcelRequestJpaIntegrationTest {

    @Autowired
    private ParcelRequestRepository parcelRequestRepository;

    @Autowired
    private TripRepository tripRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @Transactional
    void shouldUseWaitingPriceAsDefaultStatus() {
        Role role = roleRepository.findByRoleName(RoleName.CLIENT)
                .orElseThrow();

        User driver = new User();
        driver.setName("Parcel Test Driver");
        driver.setEmail("parcel-driver-" + UUID.randomUUID() + "@example.com");
        driver.setPassword("test-password");
        driver.setLanguage(Language.RU);
        driver.addRole(role);

        driver = userRepository.saveAndFlush(driver);

        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(driver);
        vehicle.setType(VehicleType.CAR);
        vehicle.setBrand("Test");
        vehicle.setModel("Car");
        vehicle.setLicensePlate("TEST-" + UUID.randomUUID().toString().substring(0, 8));
        vehicle.setColor("White");
        vehicle.setPassengerCapacity(4);
        vehicle.setLoadCapacityKg(BigDecimal.valueOf(500));

        vehicle = vehicleRepository.saveAndFlush(vehicle);

        Location from = new Location();
        from.setLabel("Bishkek");
        from.setLatitude(BigDecimal.valueOf(42.8746));
        from.setLongitude(BigDecimal.valueOf(74.5698));
        from.setLocalityKey("bishkek");
        from.setLocalityName("Bishkek");

        Location to = new Location();
        to.setLabel("Osh");
        to.setLatitude(BigDecimal.valueOf(40.5139));
        to.setLongitude(BigDecimal.valueOf(72.8161));
        to.setLocalityKey("osh");
        to.setLocalityName("Osh");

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

        ParcelRequest request = new ParcelRequest();
        request.setTrip(trip);
        request.setSender(driver);
        request.setDescription("Test parcel");

        ParcelRequest savedRequest = parcelRequestRepository.saveAndFlush(request);

        assertNotNull(savedRequest.getId());
        assertEquals(
                kg.attractor.sapargo.models.enums.ParcelRequestStatus.WAITING_PRICE,
                savedRequest.getStatus()
        );

        UUID requestId = savedRequest.getId();

        entityManager.clear();

        ParcelRequest foundRequest = parcelRequestRepository.findById(requestId)
                .orElseThrow();

        assertEquals(
                kg.attractor.sapargo.models.enums.ParcelRequestStatus.WAITING_PRICE,
                foundRequest.getStatus()
        );
    }
}