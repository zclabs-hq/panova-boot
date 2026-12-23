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

package cn.zclabs.panova.modules.system.infrastructure.message.scene;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.enums.MessagePriority;
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneProvider;
import cn.zclabs.panova.modules.system.domain.enums.MonitorAlertTarget;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 平台运行告警场景，接收人由平台配置，不在代码中指定用户或角色
 * 未知异常按指纹合并，traceId 来源告警全局合并，冷却期为 30 分钟
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-30
 */
@Component
public class SysAlarmMessageSceneProvider implements MessageSceneProvider {

    /**
     * 未知异常告警的跳转目标：日志中心的异常日志，按指纹列出这个问题的记录
     */
    public static final String LOG_EXCEPTION_ROUTE = "LogException";

    /**
     * 异常类名变量的长度上限，{@code SysAlarmHook} 按它截断取值
     */
    public static final int EXCEPTION_CLASS_MAX_LENGTH = 255;

    /**
     * 异常信息变量的长度上限
     */
    public static final int EXCEPTION_MESSAGE_MAX_LENGTH = 500;

    /**
     * 抛出位置变量的长度上限
     */
    public static final int LOCATION_MAX_LENGTH = 255;

    /**
     * 请求路径变量的长度上限，两个告警场景共用
     */
    public static final int REQUEST_PATH_MAX_LENGTH = 300;

    /**
     * 实例标识变量的长度上限，两个告警场景共用
     */
    public static final int INSTANCE_ID_MAX_LENGTH = 128;

    /**
     * traceId 变量的长度上限
     */
    public static final int TRACE_ID_MAX_LENGTH = 64;

    /**
     * 来源地址变量的长度上限
     */
    public static final int REMOTE_ADDR_MAX_LENGTH = 64;

    /**
     * 监控告警数值文本的长度上限
     */
    public static final int MONITOR_VALUE_MAX_LENGTH = 64;

    /**
     * 监控组件状态摘要的长度上限
     */
    public static final int MONITOR_COMPONENT_STATUS_MAX_LENGTH = 500;

    /**
     * 未知异常告警：请求出现未处理的系统异常、返回 500 时发送，按问题指纹合并
     */
    public static final MessageSceneDefinition EXCEPTION_ALARM = MessageSceneDefinition
        .builder("system.exception.alarm")
        .category(MessageCategory.SYSTEM)
        .priority(MessagePriority.IMPORTANT)
        .variable("exceptionClass", MessageVariableType.STRING, EXCEPTION_CLASS_MAX_LENGTH,
            "java.lang.NullPointerException")
        .variable("exceptionMessage", MessageVariableType.STRING, EXCEPTION_MESSAGE_MAX_LENGTH,
            "Cannot invoke \"Customer.getName()\" because \"customer\" is null")
        .variable("location", MessageVariableType.STRING, LOCATION_MAX_LENGTH, "SalesOrderService.create:128")
        .variable("requestPath", MessageVariableType.STRING, REQUEST_PATH_MAX_LENGTH, "POST /sales/order/create")
        .variable("instanceId", MessageVariableType.STRING, INSTANCE_ID_MAX_LENGTH, "panova-boot-1:4021")
        .variable("occurrenceCount", MessageVariableType.NUMBER, "12")
        .variable("firstOccurredAt", MessageVariableType.DATETIME, "2026-10-26T09:15:00+08:00")
        .variable("lastOccurredAt", MessageVariableType.DATETIME, "2026-10-26T09:42:00+08:00")
        .variable("traceId", MessageVariableType.STRING, TRACE_ID_MAX_LENGTH, "4bf92f3577b34da6a3ce929d0e0e4736")
        .variable("fingerprint", MessageVariableType.STRING, 64,
            "9f2c4e1a7b3d5f6081a2b4c6d8e0f1a3b5c7d9e1f3a5b7c9d1e3f5a7b9c1d3e5")
        .action(LOG_EXCEPTION_ROUTE, "fingerprint")
        .defaultChannels(MessageChannel.IN_APP, MessageChannel.EMAIL)
        .build();

    /**
     * 开启入站信任后，请求 X-Trace-Source 与后端密钥不符时的告警，全系统共用 30 分钟冷却期
     * 仅包含最近来源地址和接口，不包含密钥或请求头值
     */
    public static final MessageSceneDefinition TRACE_UNTRUSTED = MessageSceneDefinition
        .builder("system.trace.untrusted")
        .category(MessageCategory.SYSTEM)
        .priority(MessagePriority.IMPORTANT)
        .variable("remoteAddr", MessageVariableType.STRING, REMOTE_ADDR_MAX_LENGTH, "203.0.113.25")
        .variable("requestPath", MessageVariableType.STRING, REQUEST_PATH_MAX_LENGTH, "GET /sys/user/page")
        .variable("instanceId", MessageVariableType.STRING, INSTANCE_ID_MAX_LENGTH, "panova-boot-1:4021")
        .variable("occurrenceCount", MessageVariableType.NUMBER, "36")
        .variable("firstOccurredAt", MessageVariableType.DATETIME, "2026-10-26T09:15:00+08:00")
        .variable("lastOccurredAt", MessageVariableType.DATETIME, "2026-10-26T09:42:00+08:00")
        .defaultChannels(MessageChannel.IN_APP, MessageChannel.EMAIL)
        .build();

    /**
     * 监控指标超阈值告警：实例资源或 5xx 错误率连续超标达到策略阈值时触发
     */
    public static final MessageSceneDefinition MONITOR_THRESHOLD_ALARM = MessageSceneDefinition
        .builder("system.monitor.threshold.alarm")
        .category(MessageCategory.SYSTEM)
        .priority(MessagePriority.IMPORTANT)
        .variable("instanceId", MessageVariableType.STRING, INSTANCE_ID_MAX_LENGTH, "panova-boot-1:4021")
        .enumVariable("metricName", MonitorAlertTarget.TARGET_KEY_PREFIX, MonitorAlertTarget.CPU.name())
        .variable("currentValue", MessageVariableType.STRING, MONITOR_VALUE_MAX_LENGTH, "92.4%")
        .variable("thresholdValue", MessageVariableType.STRING, MONITOR_VALUE_MAX_LENGTH, "85%")
        .variable("breachMinutes", MessageVariableType.NUMBER, "3")
        .variable("occurredAt", MessageVariableType.DATETIME, "2026-12-06T09:15:00+08:00")
        .defaultChannels(MessageChannel.IN_APP, MessageChannel.EMAIL)
        .build();

    /**
     * 监控实例失联或健康检查异常告警：实例心跳超时失联或健康状态变为异常时触发
     */
    public static final MessageSceneDefinition MONITOR_INSTANCE_DOWN = MessageSceneDefinition
        .builder("system.monitor.instance.down")
        .category(MessageCategory.SYSTEM)
        .priority(MessagePriority.IMPORTANT)
        .variable("instanceId", MessageVariableType.STRING, INSTANCE_ID_MAX_LENGTH, "panova-boot-1:4021")
        .enumVariable("reason", MonitorAlertTarget.REASON_KEY_PREFIX, MonitorAlertTarget.INSTANCE_OFFLINE.name())
        .variable("lastOnlineAt", MessageVariableType.DATETIME, "2026-12-06T09:12:00+08:00")
        .variable("componentStatus", MessageVariableType.STRING, MONITOR_COMPONENT_STATUS_MAX_LENGTH,
            "db=UP, redis=UP")
        .variable("occurredAt", MessageVariableType.DATETIME, "2026-12-06T09:15:00+08:00")
        .defaultChannels(MessageChannel.IN_APP, MessageChannel.EMAIL)
        .build();

    /**
     * 监控告警恢复通知：已告警指标回落至恢复阈值或失联实例重新上线后触发
     */
    public static final MessageSceneDefinition MONITOR_RECOVERED = MessageSceneDefinition
        .builder("system.monitor.recovered")
        .category(MessageCategory.SYSTEM)
        .priority(MessagePriority.NORMAL)
        .variable("instanceId", MessageVariableType.STRING, INSTANCE_ID_MAX_LENGTH, "panova-boot-1:4021")
        .enumVariable("alertTarget", MonitorAlertTarget.TARGET_KEY_PREFIX, MonitorAlertTarget.CPU.name())
        .variable("currentValue", MessageVariableType.STRING, MONITOR_VALUE_MAX_LENGTH, "42.1%")
        .variable("recoveredAt", MessageVariableType.DATETIME, "2026-12-06T09:28:00+08:00")
        .defaultChannels(MessageChannel.IN_APP, MessageChannel.EMAIL)
        .build();

    /**
     * 将告警文本整理为场景变量，空白显示占位符，超长时保留省略号
     *
     * @param value     原始文本
     * @param maxLength 场景声明的字符数上限
     * @return {@link String} 写入告警消息的文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static String abbreviateVariable(String value, int maxLength) {
        return StringUtils.isBlank(value) ? Chars.PLACEHOLDER : StringUtils.abbreviate(value, maxLength);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-30
     */
    @Override
    public List<MessageSceneDefinition> scenes() {
        return List.of(EXCEPTION_ALARM, TRACE_UNTRUSTED, MONITOR_THRESHOLD_ALARM, MONITOR_INSTANCE_DOWN,
            MONITOR_RECOVERED);
    }
}
