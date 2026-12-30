package fr.arcadia.pelote.cable;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Short writing of an amount: 16, 512 kFE, 4.1 MFE, 2.5 B. */
final class Amounts {
    private Amounts() {
    }

    static String of(Cargo cargo, int amount) {
        return switch (cargo) {
            case ITEMS -> Integer.toString(amount);
            case ENERGY -> amount >= 1_000_000 ? shortened(amount, 1_000_000) + " MFE"
                : amount >= 1_000 ? shortened(amount, 1_000) + " kFE" : amount + " FE";
            case FLUID, CHEMICAL -> amount >= 1_000 ? shortened(amount, 1_000) + " B" : amount + " mB";
        };
    }

    private static String shortened(int amount, int unit) {
        return BigDecimal.valueOf(amount).divide(BigDecimal.valueOf(unit), 1, RoundingMode.HALF_UP)
            .stripTrailingZeros().toPlainString();
    }
}
