package com.moonligh.report.api.req;

/** 危急 / 覆盖类人工复核结案（不产生普通字段修订）。 */
public record ResolveReviewReq(
        /** 结案结论。 */
        String resolution,
        /** 结案说明。 */
        String note) {
}
