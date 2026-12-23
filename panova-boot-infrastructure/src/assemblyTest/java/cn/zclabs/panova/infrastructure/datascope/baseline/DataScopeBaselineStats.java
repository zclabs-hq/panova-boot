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

package cn.zclabs.panova.infrastructure.datascope.baseline;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 数据权限性能基线：固定规模、warm-up、分位数与机器可读摘要；延迟只记录不断言绝对值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
public final class DataScopeBaselineStats {

    /**
     * 输出性能基线结果的日志入口
     */
    private static final Logger log = LoggerFactory.getLogger(DataScopeBaselineStats.class);

    /**
     * 性能基线预置的菜单数量
     */
    public static final int MENU_COUNT = 110;

    /**
     * 性能基线预置的组织数量
     */
    public static final int ORG_COUNT = 50;

    /**
     * 性能基线预置的部门数量
     */
    public static final int DEPT_COUNT = 200;

    /**
     * 性能基线预置的订单数量
     */
    public static final int ORDER_COUNT = 500;

    /**
     * 正式计时前执行的预热次数
     */
    public static final int WARMUP = 50;

    /**
     * 性能基线正式采样次数
     */
    public static final int ITERATIONS = 250;

    /**
     * 单角色基线场景使用的角色数量
     */
    public static final int SINGLE_ROLE = 1;

    /**
     * 多角色基线场景使用的角色数量
     */
    public static final int MULTI_ROLE = 3;

    private DataScopeBaselineStats() {
    }

    /**
     * 纳秒样本的 p50 / p95（下标法）
     *
     * @param nanos 样本
     * @return {@link Percentiles} p50、p95 纳秒
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public static Percentiles percentiles(long[] nanos) {
        long[] sorted = Arrays.copyOf(nanos, nanos.length);
        Arrays.sort(sorted);
        return new Percentiles(pick(sorted, 0.50), pick(sorted, 0.95));
    }

    /**
     * 先 warm-up 再测量，返回每次耗时纳秒
     *
     * @param warmup     预热次数
     * @param iterations 测量次数
     * @param action     被测动作
     * @return {@code long[]} 测量样本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public static long[] measure(int warmup, int iterations, Runnable action) {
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

    /**
     * 把分位数与计数打成 Markdown 行，便于任务文档粘贴
     *
     * @param label       场景名
     * @param nanos       延迟样本
     * @param countFields 计数项
     * @return {@link String} Markdown 行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public static String markdownRow(String label, long[] nanos, Map<String, Long> countFields) {
        Percentiles p = percentiles(nanos);
        StringBuilder counts = new StringBuilder();
        for (Map.Entry<String, Long> entry : countFields.entrySet()) {
            if (!counts.isEmpty()) {
                counts.append(", ");
            }
            counts.append(entry.getKey()).append('=').append(entry.getValue());
        }
        return "| %s | %d | %d | %s |".formatted(label, p.p50Nanos(), p.p95Nanos(), counts);
    }

    /**
     * 机器可读 JSON 对象片段（单行）
     *
     * @param label       场景
     * @param nanos       延迟
     * @param countFields 计数
     * @return {@link String} JSON 对象文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public static String jsonLine(String label, long[] nanos, Map<String, Long> countFields) {
        Percentiles p = percentiles(nanos);
        StringBuilder json = new StringBuilder();
        json.append("{\"scenario\":\"").append(escape(label)).append("\",");
        json.append("\"p50Nanos\":").append(p.p50Nanos()).append(',');
        json.append("\"p95Nanos\":").append(p.p95Nanos()).append(',');
        json.append("\"counts\":{");
        boolean first = true;
        for (Map.Entry<String, Long> entry : countFields.entrySet()) {
            if (!first) {
                json.append(',');
            }
            first = false;
            json.append('"').append(escape(entry.getKey())).append("\":").append(entry.getValue());
        }
        json.append("}}");
        return json.toString();
    }

    /**
     * 环境指纹
     *
     * @return {@link Map} JDK / OS / 核数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public static Map<String, String> environment() {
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

    /**
     * 可变计数器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public static final class Counter {

        /**
         * 可重置的原子计数值，用于统计被测操作的调用次数
         */
        private final AtomicLong value = new AtomicLong();

        /**
         * 加一
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-22
         */
        public void increment() {
            value.incrementAndGet();
        }

        /**
         * 加指定值
         *
         * @param delta 增量
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-22
         */
        public void add(long delta) {
            value.addAndGet(delta);
        }

        /**
         * 当前值
         *
         * @return {@code long} 计数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-22
         */
        public long get() {
            return value.get();
        }

        /**
         * 归零
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-22
         */
        public void reset() {
            value.set(0L);
        }
    }

    /**
     * 分位数
     *
     * @param p50Nanos p50
     * @param p95Nanos p95
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public record Percentiles(long p50Nanos, long p95Nanos) {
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

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /**
     * 收集 JSON 行并打印
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public static final class Report {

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

        /**
         * @param suite 套件名
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-22
         */
        public Report(String suite) {
            this.suite = suite;
        }

        /**
         * 追加场景
         *
         * @param label  场景
         * @param nanos  延迟
         * @param counts 计数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-22
         */
        public void add(String label, long[] nanos, Map<String, Long> counts) {
            jsonLines.add(jsonLine(label, nanos, counts));
            markdownRows.add(markdownRow(label, nanos, counts));
        }

        /**
         * 通过 SLF4J 输出基线摘要，供 Gradle test XML / 任务文档收录
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-22
         */
        public void print() {
            log.info("=== DATA_SCOPE_BASELINE suite={} ===", suite);
            log.info("env={}", environment());
            log.info("fixed={{menu={}, org={}, dept={}, order={}, warmup={}, iterations={}, singleRole={}, multiRole={}}}",
                MENU_COUNT, ORG_COUNT, DEPT_COUNT, ORDER_COUNT, WARMUP, ITERATIONS, SINGLE_ROLE, MULTI_ROLE);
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
}
