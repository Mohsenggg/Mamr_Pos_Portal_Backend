package com.mamr.management_portal_backend.common.business.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class PricingCalculator {

    public static final int MONEY_SCALE = 2;
    public static final int QUANTITY_SCALE = 3;
    public static final int DIVISION_SCALE = 6;
    public static final BigDecimal ZERO_MONEY = new BigDecimal("0.00");
    public static final BigDecimal ZERO_QUANTITY = new BigDecimal("0.000");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private PricingCalculator() {
    }

    public static BigDecimal normalizeMoney(BigDecimal value) {
        if (value == null) {
            return ZERO_MONEY;
        }
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal normalizeNullableMoney(BigDecimal value) {
        return value == null ? null : value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal normalizeQuantity(BigDecimal value) {
        if (value == null) {
            return ZERO_QUANTITY;
        }
        return value.setScale(QUANTITY_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal normalizeNullableQuantity(BigDecimal value) {
        return value == null ? null : value.setScale(QUANTITY_SCALE, RoundingMode.HALF_UP);
    }

    // Calculates ((selling - buying) / buying) * 100 rounded HALF_UP to scale 2
    public static BigDecimal calculateMarkupPercentage(BigDecimal buyingPrice, BigDecimal sellingPrice) {
        if (buyingPrice == null || sellingPrice == null || buyingPrice.compareTo(BigDecimal.ZERO) <= 0) {
            return ZERO_MONEY;
        }
        return sellingPrice
                .subtract(buyingPrice)
                .divide(buyingPrice, DIVISION_SCALE, RoundingMode.HALF_UP)
                .multiply(ONE_HUNDRED)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    // Calculates buyingPrice * (1 + markupPercentage / 100) rounded HALF_UP to scale 2
    public static BigDecimal recalculateSellingPrice(BigDecimal buyingPrice, BigDecimal markupPercentage) {
        BigDecimal safeBuying = normalizeMoney(buyingPrice);
        BigDecimal safeMarkup = normalizeMoney(markupPercentage);
        BigDecimal multiplier = BigDecimal.ONE.add(safeMarkup.divide(ONE_HUNDRED, DIVISION_SCALE, RoundingMode.HALF_UP));
        return safeBuying.multiply(multiplier).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
