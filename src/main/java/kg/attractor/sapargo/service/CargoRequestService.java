package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.CargoRequestCreateRequest;
import kg.attractor.sapargo.models.CargoRequest;

public interface CargoRequestService {
    CargoRequest create(CargoRequestCreateRequest request);
}
