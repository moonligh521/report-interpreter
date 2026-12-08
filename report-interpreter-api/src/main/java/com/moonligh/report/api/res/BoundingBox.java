package com.moonligh.report.api.res;

/**
 * 原文区域（页内归一化坐标）。
 */
public record BoundingBox(
        /** 左上角横坐标，相对页宽。 */
        double x,
        /** 左上角纵坐标，相对页高。 */
        double y,
        /** 宽度，相对页宽。 */
        double width,
        /** 高度，相对页高。 */
        double height) {
}