package kg.attractor.sapargo.models.enums;

import java.util.List;

public enum CatalogKind {
    SERVICE_TYPE(false),
    SERVICE_CATEGORY(true),
    VEHICLE_TYPE(true),
    BODY_TYPE(false),
    PARCEL_CATEGORY(true),
    ANIMAL_TYPE(true);

    private final boolean editable;

    CatalogKind(boolean editable) {
        this.editable = editable;
    }

    public boolean isEditable() {
        return editable;
    }

    public List<String> applicability() {
        return switch (this) {
            case VEHICLE_TYPE -> List.of(CatalogUsage.PASSENGER, CatalogUsage.CARGO, CatalogUsage.ANIMALS);
            case SERVICE_CATEGORY -> List.of(CatalogUsage.CARGO, CatalogUsage.ANIMALS);
            default -> List.of();
        };
    }
}
