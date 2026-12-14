package com.moonligh.report.domain.rule;

/**
 * 人口学解析结果。facts 全空时 incomplete 必须为 true；禁止用 Map 扩展。
 */
public record PatientFactsResolution(
        /** 人群事实 */
        PatientFacts facts,
        /** 来源 */
        FactsSource source,
        /** 是否不完整 */
        boolean incomplete,
        /** 明细码 */
        String detailCode) {

    /** 校验事实和来源，空白事实必须标不完整。 */
    public PatientFactsResolution {
        // 事实不能为空
        if (facts == null) {
            // 拒绝缺少事实
            throw new IllegalArgumentException("facts is required");
        }
        // 来源不能为空
        if (source == null) {
            // 拒绝缺少来源
            throw new IllegalArgumentException("source is required");
        }
        // 空白事实却标成完整则拒绝
        if (isBlankFacts(facts) && !incomplete) {
            // 拒绝把未知事实标成完整
            throw new IllegalArgumentException("UNKNOWN facts must be incomplete");
        }
        // 空白明细码视为没有
        detailCode = detailCode == null || detailCode.isBlank() ? null : detailCode;
    }

    /** 造一条不完整的未知事实。 */
    public static PatientFactsResolution unknown(FactsSource source, String detailCode) {
        // 返回未知且不完整
        return new PatientFactsResolution(PatientFacts.UNKNOWN, source, true, detailCode);
    }

    /** 年龄、性别和妊娠是否都空。 */
    private static boolean isBlankFacts(PatientFacts f) {
        // 三项都空才算空白事实
        return f.age() == null
                && (f.sex() == null || f.sex().isBlank())
                && (f.pregnancyStatus() == null || f.pregnancyStatus().isBlank());
    }
}
