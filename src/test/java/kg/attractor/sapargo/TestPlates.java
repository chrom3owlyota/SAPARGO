package kg.attractor.sapargo;

import java.util.concurrent.ThreadLocalRandom;

public final class TestPlates {
    private static final String LETTERS = "ABCEHKMOPTXY";

    private TestPlates() {
    }

    public static String random() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        StringBuilder plate = new StringBuilder(String.format("0%d%03d", random.nextInt(1, 10), random.nextInt(1000)));
        for (int i = 0; i < 3; i++) plate.append(LETTERS.charAt(random.nextInt(LETTERS.length())));
        return plate.toString();
    }
}
