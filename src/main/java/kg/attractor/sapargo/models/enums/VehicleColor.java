package kg.attractor.sapargo.models.enums;

public enum VehicleColor {
    WHITE,
    BLACK,
    GRAY,
    SILVER,
    RED,
    BLUE,
    LIGHT_BLUE,
    GREEN,
    BEIGE,
    BROWN,
    YELLOW,
    ORANGE,
    PURPLE,
    BURGUNDY,
    GOLD;

    public static boolean isKnown(String value) {
        if (value == null) {
            return false;
        }
        for (VehicleColor color : values()) {
            if (color.name().equals(value)) {
                return true;
            }
        }
        return false;
    }
}