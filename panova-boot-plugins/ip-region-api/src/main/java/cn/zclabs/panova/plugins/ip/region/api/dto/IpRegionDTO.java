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

package cn.zclabs.panova.plugins.ip.region.api.dto;

import cn.zclabs.panova.common.constants.Chars;
import lombok.Builder;
import org.apache.commons.lang3.StringUtils;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * IP 归属地的结构化结果，各实现把自己的原始格式解析成本类型；调用方不再感知实现方的文本约定
 * <p>
 * 字段缺失用 {@code null} 或空串表示，任何一个实现都不得用 {@code "0"} 之类占位符
 * {@code countryCode} 为 ISO 3166-1 alpha-2，离线库没有国家编码时留空
 *
 * @param country     国家或地区名称
 * @param countryCode 国家或地区编码，实现无法提供时为空
 * @param province    一级行政区
 * @param city        城市
 * @param isp         运营商
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-23
 */
@Builder
public record IpRegionDTO(String country, String countryCode, String province, String city, String isp) {

    /**
     * 没有任何归属地信息的结果，供未登记实现、查询失败或未知 IP 使用
     */
    public static final IpRegionDTO EMPTY = IpRegionDTO.builder().build();

    /**
     * 是否没有任何可展示的归属地字段；{@code countryCode} 不算展示字段
     *
     * @return {@code true} 表示国家、省份、城市和运营商全部为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    public boolean isEmpty() {
        return Stream.of(country, province, city, isp).allMatch(StringUtils::isBlank);
    }

    /**
     * 拼成日志和会话记录使用的一行文本，按国家、省份、城市、运营商顺序用竖线连接，跳过空段
     *
     * @return {@link String} 如 {@code 中国|上海|上海|电信}；没有任何字段时为空串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    public String display() {
        return Stream.of(country, province, city, isp)
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(StringUtils::isNotEmpty)
            .collect(Collectors.joining(Chars.PIPE));
    }
}
