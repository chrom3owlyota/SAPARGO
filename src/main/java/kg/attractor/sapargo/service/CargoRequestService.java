package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.CargoRequestCreateRequest;
import kg.attractor.sapargo.dto.AnimalRequestCreateRequest;
import kg.attractor.sapargo.models.CargoRequest;

public interface CargoRequestService {
    CargoRequest findEntity(java.util.UUID id);
    CargoRequest lockEntity(java.util.UUID id);

    CargoRequest create(CargoRequestCreateRequest request);
    void updateAnimalCount(java.util.UUID id, int count);
    CargoRequest createAnimals(AnimalRequestCreateRequest request);
    CargoRequest update(CargoRequest cargoRequest, CargoRequestCreateRequest request);
    CargoRequest updateAnimals(CargoRequest animalRequest, AnimalRequestCreateRequest request);
}
