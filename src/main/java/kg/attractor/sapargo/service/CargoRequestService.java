package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.CargoRequestCreateRequest;
import kg.attractor.sapargo.dto.AnimalRequestCreateRequest;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.enums.CargoRequestKind;

public interface CargoRequestService {
    CargoRequest findEntity(java.util.UUID id);
    CargoRequest lockEntity(java.util.UUID id);

    CargoRequest create(CargoRequestCreateRequest request);
    void updateAnimalCount(java.util.UUID id, int count);
    String getTelegramContact(java.util.UUID id, CargoRequestKind kind);
    CargoRequest createAnimals(AnimalRequestCreateRequest request);
    CargoRequest update(CargoRequest cargoRequest, CargoRequestCreateRequest request);
    CargoRequest updateAnimals(CargoRequest animalRequest, AnimalRequestCreateRequest request);
}
