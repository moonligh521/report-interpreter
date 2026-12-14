package com.moonligh.report.domain.trend;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import com.moonligh.report.infrastructure.persistence.TrendPointRow;

/**
 * 趋势可比性判定（T-R1 / T-R2）：
 * 同 canonical 不同标本 → 默认不可自动比；
 * 规范化单位不一致 → 视为不可换算。
 */
public final class TrendComparability {

    /** 是否可比，以及不可比时的原因码。 */
    public record Decision(
            /** 是否可以自动比较。 */
            boolean comparable,
            /** 不可比原因码，可比时为空。 */
            String reason) {
    }

    private TrendComparability() {
    }

    /** 判断一组趋势点能否放在一起比较。 */
    public static Decision evaluate(List<TrendPointRow> rows) {
        // 没有点则视为可比。
        if (rows == null || rows.isEmpty()) {
            return new Decision(true, null);
        }
        Set<String> specimens = new HashSet<>();
        Set<String> units = new HashSet<>();
        boolean missingTime = false;
        // 收集标本、单位，并看是否缺时间。
        for (TrendPointRow r : rows) {
            // 没有标本时间则记一笔。
            if (r.specimenTime() == null) {
                missingTime = true;
            }
            // 有标本类型则收入，没有则记空。
            if (r.specimenType() != null && !r.specimenType().isBlank()) {
                // 写入规范化标本类型。
                specimens.add(r.specimenType().trim().toUpperCase(Locale.ROOT));
            } else {
                // 写入空标本。
                specimens.add("");
            }
            // 有单位则收入。
            if (r.normalizedUnit() != null && !r.normalizedUnit().isBlank()) {
                // 写入规范化单位。
                units.add(r.normalizedUnit().trim().toUpperCase(Locale.ROOT));
            // 有数值却没单位则记空单位。
            } else if (r.normalizedValue() != null) {
                // 写入空单位。
                units.add("");
            }
        }
        // 标本多于一种则不可比。
        if (specimens.size() > 1) {
            return new Decision(false, TrendIncomparableReason.SPECIMEN_MISMATCH);
        }
        // 单位多于一种则不可比。
        if (units.size() > 1) {
            return new Decision(false, TrendIncomparableReason.UNIT_NOT_CONVERTIBLE);
        }
        // 多点且缺时间则不可比。
        if (missingTime && rows.size() > 1) {
            return new Decision(false, TrendIncomparableReason.MISSING_SPECIMEN_TIME);
        }
        return new Decision(true, null);
    }

    /** 是否同一标本类型（忽略大小写；双方皆空视为同）。 */
    public static boolean sameSpecimen(String a, String b) {
        return Objects.equals(norm(a), norm(b));
    }

    /** 标本类型规范化：空白视为空串，其余去空白并转大写。 */
    private static String norm(String s) {
        return s == null || s.isBlank() ? "" : s.trim().toUpperCase(Locale.ROOT);
    }
}
