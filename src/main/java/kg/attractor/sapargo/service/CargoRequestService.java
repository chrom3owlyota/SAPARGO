
package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.CargoRequestCreateRequest;
import kg.attractor.sapargo.dto.CargoRequestSearchRequest;
import kg.attractor.sapargo.models.CargoRequest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

public interface CargoRequestService {

    CargoRequest create(CargoRequestCreateRequest request);

    @Transactional(readOnly = true)
    List<CargoRequest> search(CargoRequestSearchRequest request);

    @Transactional(readOnly = true)
    List<CargoRequest> findMyRequests();

    @Transactional(readOnly = true)
    CargoRequest findById(UUID id);
}
