package com.chrononote.common.util;

import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.exception.BusinessException;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MoneyUtils {

    public static final int SCALE = 2;
    public static final RoundingMode ROUNDING_MODE = RoundingMode.HALF_UP;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE, ROUNDING_MODE);

    private MoneyUtils() {
    }

    public static BigDecimal zero() {
        return ZERO;
    }

    public static BigDecimal scale(BigDecimal value) {
        if (value == null) {
            return ZERO;
        }
        return value.setScale(SCALE, ROUNDING_MODE);
    }

    public static BigDecimal requirePositive(BigDecimal value, String fieldName) {
        if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, fieldName + "必须大于0");
        }
        return scale(value);
    }

    public static String format(BigDecimal value) {
        return scale(value).toPlainString();
    }
}
