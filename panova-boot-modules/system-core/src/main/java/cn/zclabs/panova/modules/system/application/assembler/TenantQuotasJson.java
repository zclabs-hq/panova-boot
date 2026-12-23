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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.modules.system.api.enums.TenantQuotaType;
import cn.zclabs.panova.modules.system.domain.valueobject.TenantQuotas;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import tools.jackson.databind.JsonNode;

import java.util.EnumMap;
import java.util.Map;

/**
 * 配额配置与 JSON 互转，请求中的无效配额会被拒绝，数据库中的无效项会记录日志后跳过
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Slf4j
public final class TenantQuotasJson {

    private TenantQuotasJson() {
    }

    /**
     * 校验请求中的配额，未知编码、空值、小数、字符串或小于 -1 的值都拒绝
     *
     * @param node 请求中的配额对象
     * @return {@link TenantQuotas} 配额配置
     * @throws BizException 配额格式不正确时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public static TenantQuotas parseRequest(JsonNode node) {
        if (node == null || !node.isObject()) {
            throw BizException.i18n("system.tenant-quota.invalid");
        }
        Map<TenantQuotaType, Long> values = new EnumMap<>(TenantQuotaType.class);
        for (var entry : node.properties()) {
            TenantQuotaType type = TenantQuotaType.of(entry.getKey());
            if (type == null || !isValid(entry.getValue())) {
                throw BizException.i18n("system.tenant-quota.invalid");
            }
            values.put(type, entry.getValue().longValue());
        }
        return new TenantQuotas(values);
    }

    /**
     * 读取库中的配额，跳过无法识别的项目并记录日志，避免无效配额导致租户资料读取失败
     *
     * @param json 库中的 JSON 文本
     * @return {@link TenantQuotas} 配额配置，空值或格式错误时为空配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public static TenantQuotas parseStored(String json) {
        if (StringUtils.isBlank(json)) {
            return TenantQuotas.empty();
        }
        JsonNode node = JsonUtils.fromJson(json, JsonNode.class);
        if (node == null || !node.isObject()) {
            log.warn("[TenantQuota] 配额不是 JSON 对象，按空配置读取：{}", json);
            return TenantQuotas.empty();
        }
        Map<TenantQuotaType, Long> values = new EnumMap<>(TenantQuotaType.class);
        for (var entry : node.properties()) {
            TenantQuotaType type = TenantQuotaType.of(entry.getKey());
            if (type == null) {
                continue;
            }
            if (isValid(entry.getValue())) {
                values.put(type, entry.getValue().longValue());
            } else {
                log.warn("[TenantQuota] 忽略无效配额 {}={}，改为继承或不限", entry.getKey(), entry.getValue());
            }
        }
        return new TenantQuotas(values);
    }

    /**
     * 写入库的 JSON 文本
     *
     * @param quotas 配额配置
     * @return {@link String} JSON 对象文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public static String toJson(TenantQuotas quotas) {
        return JsonUtils.toJson(quotas == null ? Map.of() : quotas.toCodeMap());
    }

    /**
     * 将额度写为 JSON 数字，避免全局序列化配置把 Long 类型的额度转为字符串
     *
     * @param quotas 配额配置
     * @return {@link JsonNode} 编码到额度的对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public static JsonNode toNode(TenantQuotas quotas) {
        var node = JsonUtils.newObjectNode();
        if (quotas != null) {
            quotas.toCodeMap().forEach(node::put);
        }
        return node;
    }

    /**
     * 判断单项是否为不小于 -1 的整数
     *
     * @param value 配额值
     * @return {@code boolean} 有效时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    private static boolean isValid(JsonNode value) {
        return value != null && value.isIntegralNumber() && value.canConvertToLong()
            && value.longValue() >= TenantQuotas.UNLIMITED;
    }
}
