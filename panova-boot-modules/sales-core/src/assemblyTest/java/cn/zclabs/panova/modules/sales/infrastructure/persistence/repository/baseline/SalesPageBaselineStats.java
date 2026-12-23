/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev). All rights reserved.
 *
 * This file is part of Panova and is licensed under the Panova Source License, Version 1.0.
 * Free for personal, non-commercial study and internal, non-production evaluation only.
 * Commercial use, production deployment, and customer delivery require prior authorization.
 *
 * Provided "AS IS", without warranty of any kind.
 * See the LICENSE file in the repository root for full terms and authorization requests.
 */

package cn.zclabs.panova.modules.sales.infrastructure.persistence.repository.baseline;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * sales-core 段基线统计（常量与其他段对齐）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-06
 */
final class SalesPageBaselineStats {

    /**
     * 输出性能基线结果的日志入口
     */
    private static final Logger log = LoggerFactory.getLogger(SalesPageBaselineStats.class);

    /**
     * 性能基线预置的订单数量
     */
    static final int ORDER_COUNT = 500;

    /**
     * 性能基线预置的组织数量
     */
    static final int ORG_COUNT = 50;

    /**
     * 性能基线预置的部门数量
     */
    static final int DEPT_COUNT = 200;

    /**
     * 正式计时前执行的预热次数
     */
    static final int WARMUP = 50;

    /**
     * 性能基线正式采样次数
     */
    static final int ITERATIONS = 250;

    /**
     * 多角色基线场景使用的角色数量
     */
    static final int MULTI_ROLE = 3;

    private SalesPageBaselineStats() {
    }

    static long[] measure(int warmup, int iterations, Runnable action) {
        for (int index = 0; index < warmup; index++) {
            action.run();
        }
        long[] samples = new long[iterations];
        for (int index = 0; index < iterations; index++) {
            long start = System.nanoTime();
            action.run();
            samples[index] = System.nanoTime() - start;
        }
        return samples;
    }

    static Percentiles percentiles(long[] nanos) {
        long[] sorted = Arrays.copyOf(nanos, nanos.length);
        Arrays.sort(sorted);
        return new Percentiles(pick(sorted, 0.50), pick(sorted, 0.95));
    }

    static Map<String, String> environment() {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("javaVersion", System.getProperty("java.version"));
        env.put("javaVendor", System.getProperty("java.vendor"));
        env.put("osName", System.getProperty("os.name"));
        env.put("osArch", System.getProperty("os.arch"));
        env.put("osVersion", System.getProperty("os.version"));
        env.put("availableProcessors", String.valueOf(Runtime.getRuntime().availableProcessors()));
        env.put("locale", Locale.getDefault().toString());
        return env;
    }

    static final class Counter {
        /**
         * 可重置的原子计数值，用于统计被测操作的调用次数
         */
        private final AtomicLong value = new AtomicLong();

        void increment() {
            value.incrementAndGet();
        }

        long get() {
            return value.get();
        }

        void reset() {
            value.set(0L);
        }
    }

    /**
     * 按纳秒统计的耗时分位值
     *
     * @param p50Nanos 第 50 百分位耗时，单位为纳秒
     * @param p95Nanos 第 95 百分位耗时，单位为纳秒
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    record Percentiles(long p50Nanos, long p95Nanos) {
    }

    static final class Report {
        /**
         * 当前性能基线分组名称
         */
        private final String suite;
        /**
         * 按场景累积的 JSON 格式基线结果
         */
        private final List<String> jsonLines = new ArrayList<>();
        /**
         * 按场景累积的 Markdown 表格行
         */
        private final List<String> markdownRows = new ArrayList<>();

        Report(String suite) {
            this.suite = suite;
        }

        void add(String label, long[] nanos, Map<String, Long> counts) {
            Percentiles p = percentiles(nanos);
            StringBuilder countText = new StringBuilder();
            StringBuilder jsonCounts = new StringBuilder();
            boolean first = true;
            for (Map.Entry<String, Long> entry : counts.entrySet()) {
                if (!first) {
                    countText.append(", ");
                    jsonCounts.append(',');
                }
                first = false;
                countText.append(entry.getKey()).append('=').append(entry.getValue());
                jsonCounts.append('"').append(entry.getKey()).append("\":").append(entry.getValue());
            }
            markdownRows.add("| %s | %d | %d | %s |".formatted(label, p.p50Nanos(), p.p95Nanos(), countText));
            jsonLines.add("{\"scenario\":\"%s\",\"p50Nanos\":%d,\"p95Nanos\":%d,\"counts\":{%s}}"
                .formatted(label, p.p50Nanos(), p.p95Nanos(), jsonCounts));
        }

        void print() {
            log.info("=== DATA_SCOPE_BASELINE suite={} ===", suite);
            log.info("env={}", environment());
            log.info("fixed={{order={}, org={}, dept={}, warmup={}, iterations={}, multiRole={}}}",
                ORDER_COUNT, ORG_COUNT, DEPT_COUNT, WARMUP, ITERATIONS, MULTI_ROLE);
            log.info("| scenario | p50_ns | p95_ns | counts |");
            log.info("|---|---:|---:|---|");
            for (String row : markdownRows) {
                log.info("{}", row);
            }
            log.info("JSON_LINES_BEGIN");
            for (String line : jsonLines) {
                log.info("{}", line);
            }
            log.info("JSON_LINES_END");
        }
    }

    private static long pick(long[] sorted, double quantile) {
        if (sorted.length == 0) {
            return 0L;
        }
        int index = (int) Math.ceil(quantile * sorted.length) - 1;
        if (index < 0) {
            index = 0;
        }
        if (index >= sorted.length) {
            index = sorted.length - 1;
        }
        return sorted[index];
    }
}
