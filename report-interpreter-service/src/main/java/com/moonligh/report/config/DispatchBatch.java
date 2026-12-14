package com.moonligh.report.config;

/**
 * 串行外部派发每批上限。
 */
public final class DispatchBatch {

    /** 调度间隔，毫秒。 */
    public static final int INTERVAL_MS = 30_000;

    /** 单条读超时，毫秒。 */
    public static final int READ_TIMEOUT_MS = 5_000;

    /** 每批条数。间隔除以读超时。 */
    public static final int MAX = INTERVAL_MS / READ_TIMEOUT_MS;

    private DispatchBatch() {
    }

    /** 收到的条数收到 1 和上限之间。 */
    public static int clamp(int limit) {
        return Math.max(1, Math.min(MAX, limit));
    }
}
