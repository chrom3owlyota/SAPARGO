package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.CatalogItemResponse;
import kg.attractor.sapargo.models.enums.CatalogKind;

import java.util.List;

public interface CatalogService {
    List<CatalogItemResponse> active(CatalogKind kind);

    List<CatalogItemResponse> labels(CatalogKind kind);

    String requireActive(CatalogKind kind, String code, String field);

    String requireApplicable(CatalogKind kind, String code, String usage, String field);

    int maxPassengers(String vehicleType);

    boolean cargoVehicle(String code);
}
