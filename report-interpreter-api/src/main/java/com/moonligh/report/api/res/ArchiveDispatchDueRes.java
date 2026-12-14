package com.moonligh.report.api.res;

import java.util.List;

/** 档案 Outbox 批量派发结果。 */
public record ArchiveDispatchDueRes(
        /** 本批已派发的条目。 */
        List<ArchiveDispatchDueItemRes> items) {
}
