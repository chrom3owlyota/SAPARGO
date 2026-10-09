package kg.attractor.sapargo;

import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
class VehicleJpaIntegrationTest {

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Test
    @Transactional
    void shouldNotAllowTwoVehiclesForSameOwner() {
        Role role = roleRepository.findByRoleName(RoleName.CLIENT)
                .orElseThrow();

        User user = new User();
        user.setName("Vehicle Test User");
        user.setEmail("vehicle-test-" + UUID.randomUUID() + "@example.com");
        user.setPassword("test-password");
        user.setLanguage(Language.RU);
        user.addRole(role);

        user = userRepository.saveAndFlush(user);

        Vehicle firstVehicle = createVehicle(
                user,
                "FIRST-" + UUID.randomUUID().toString().substring(0, 8)
        );

        vehicleRepository.saveAndFlush(firstVehicle);

        Vehicle secondVehicle = createVehicle(
                user,
                "SECOND-" + UUID.randomUUID().toString().substring(0, 8)
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> vehicleRepository.saveAndFlush(secondVehicle)
        );
    }

    @Test
    @Transactional
    void shouldNotAllowVehicleWithNonexistentOwner() {
        User nonexistentOwner = new User();
        nonexistentOwner.setId(UUID.randomUUID());

        Vehicle vehicle = createVehicle(
                nonexistentOwner,
                "INVALID-" + UUID.randomUUID().toString().substring(0, 8)
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> vehicleRepository.saveAndFlush(vehicle)
        );
    }

    private Vehicle createVehicle(User owner, String licensePlate) {
        Vehicle vehicle = new Vehicle();

        vehicle.setOwner(owner);
        vehicle.setType(VehicleType.PORTER);
        vehicle.setBrand("Test");
        vehicle.setModel("Car");
        vehicle.setLicensePlate(licensePlate);
        vehicle.setColor("White");
        vehicle.setPassengerCapacity(4);

        return vehicle;
    }
}
