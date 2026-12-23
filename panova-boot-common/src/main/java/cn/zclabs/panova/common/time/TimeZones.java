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

package cn.zclabs.panova.common.time;

import cn.zclabs.panova.common.constants.Chars;
import org.apache.commons.lang3.StringUtils;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * 基于 JDK 构建地区时区目录，并提供 ISO 时间换算
 * 目录保留带斜线的地区标识及原始别名，排除 SystemV、Etc，另含 UTC
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
public final class TimeZones {

    /**
     * 未配置个人时区时使用的默认地区时区标识
     */
    public static final String DEFAULT_ID = "Asia/Shanghai";

    /**
     * {@link #DEFAULT_ID} 对应的时区，供固定上海日界的调用方使用
     */
    public static final ZoneId DEFAULT_ZONE = ZoneId.of(DEFAULT_ID);

    /**
     * 目录里的 UTC 标识
     */
    private static final String UTC = "UTC";

    /**
     * 可保存的时区标识，UTC 在最前
     */
    private static final List<String> AVAILABLE_ZONE_IDS = List.copyOf(loadAvailableZoneIds());

    /**
     * 供精确匹配使用的时区标识
     */
    private static final Set<String> AVAILABLE_ZONE_ID_SET = Set.copyOf(AVAILABLE_ZONE_IDS);

    /**
     * 工具类不创建实例
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    private TimeZones() {
    }

    /**
     * 返回可保存的时区标识；{@code UTC} 在最前，其余按标识排序，列表不可变
     *
     * @return {@link List} 时区标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static List<String> availableZoneIds() {
        return AVAILABLE_ZONE_IDS;
    }

    /**
     * 判断文本是否与目录中的某个 ID 完全一致；空白、偏移量和目录外的短名都不通过
     *
     * @param zoneId 待检查的时区标识
     * @return {@code boolean} 命中目录时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static boolean isSupportedZoneId(String zoneId) {
        return zoneId != null && AVAILABLE_ZONE_ID_SET.contains(zoneId);
    }

    /**
     * 把非空时区标识交给 {@link ZoneId#of(String)}；调用方必须先确认标识非空且已通过目录校验
     *
     * @param zoneId 非空时区标识
     * @return {@link ZoneId} 对应时区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static ZoneId zoneOf(String zoneId) {
        return ZoneId.of(zoneId);
    }

    /**
     * 取用户设置的时区；为空或不在目录中时回退到默认时区
     *
     * @param zoneId 时区标识，可为空
     * @return {@link ZoneId} 时区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static ZoneId zoneOrDefault(String zoneId) {
        return isSupportedZoneId(zoneId) ? zoneOf(zoneId) : DEFAULT_ZONE;
    }

    /**
     * 把时间点格式化成指定时区的 ISO 偏移文本，保留小数；只改表示，不改时间点本身
     *
     * @param instant 时间点
     * @param zone    展示时区
     * @return {@link String} 带偏移的 ISO 时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String formatOffset(Instant instant, ZoneId zone) {
        OffsetDateTime offsetDateTime = instant.atZone(zone).toOffsetDateTime();
        return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(offsetDateTime);
    }

    /**
     * 按 {@link Instant#parse(CharSequence)} 解析时间点；Z 和带秒的数字偏移都能往返；没有时区的文本由 Java 拒绝
     *
     * @param text 原始文本
     * @return {@link Instant} 时间点
     * @throws DateTimeParseException 文本为空或不是 ISO 时间点时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static Instant parseInstant(String text) {
        if (StringUtils.isBlank(text)) {
            throw new DateTimeParseException("时间点不能为空", Chars.EMPTY, 0);
        }
        return Instant.parse(text.trim());
    }

    /**
     * 收集地区时区并把 UTC 放在最前
     *
     * @return {@link List} 排序后的标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    private static List<String> loadAvailableZoneIds() {
        List<String> ids = new ArrayList<>();
        for (String id : ZoneId.getAvailableZoneIds()) {
            if (isRegionZone(id)) {
                ids.add(id);
            }
        }
        ids.sort(Comparator.naturalOrder());
        ids.addFirst(UTC);
        return ids;
    }

    /**
     * 地区标识带斜线；排除 SystemV 和 Etc，短名和固定偏移不进目录
     *
     * @param id JDK 给出的时区标识
     * @return {@code boolean} 可以进入目录时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    private static boolean isRegionZone(String id) {
        return id.contains(Chars.SLASH) && !id.startsWith("SystemV/") && !id.startsWith("Etc/");
    }
}
