package kg.attractor.sapargo.models.enums;

public enum VehicleType {
    CAR,
    MINIVAN,
    PORTER,
    GAZELLE,
    TRUCK;

    public boolean isCargo() {
        return this == PORTER || this == GAZELLE || this == TRUCK;
    }
}