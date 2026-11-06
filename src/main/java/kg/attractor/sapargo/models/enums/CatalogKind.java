package kg.attractor.sapargo.models.enums;

public enum CatalogKind {
    SERVICE_TYPE(false),
    VEHICLE_TYPE(false),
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
}
