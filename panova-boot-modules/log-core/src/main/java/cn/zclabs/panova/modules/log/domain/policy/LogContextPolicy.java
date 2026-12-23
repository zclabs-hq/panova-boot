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

package cn.zclabs.panova.modules.log.domain.policy;

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import com.google.common.primitives.Ints;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import tools.jackson.databind.node.ObjectNode;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Set;

/**
 * 提取日志展示字段，并从租户响应中移除平台排查字段
 * 平台后台保留原始 context
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
public final class LogContextPolicy {

    /**
     * 代入时被代入成员的姓名
     */
    public static final String EFFECTIVE_USER_NAME = "effective_user_name";

    /**
     * 登录和刷新时新会话的到期时间
     */
    public static final String SESSION_EXPIRED_AT = "session_expired_at";

    /**
     * 会话过期记录中会话的到期时间
     */
    public static final String EXPIRED_AT = "expired_at";

    /**
     * 会话撤销原因
     */
    public static final String REVOKE_REASON = "revoke_reason";

    /**
     * 顶替旧会话的新会话 ID
     */
    public static final String REPLACED_BY_SESSION_ID = "replaced_by_session_id";

    /**
     * 被顶替会话的客户端 IP
     */
    public static final String REPLACED_SESSION_CLIENT_IP = "replaced_session_client_ip";

    /**
     * 被顶替会话的创建时间
     */
    public static final String REPLACED_SESSION_CREATED_AT = "replaced_session_created_at";

    /**
     * 检测到令牌复用后撤销的会话数
     */
    public static final String REVOKED_SESSION_COUNT = "revoked_session_count";

    /**
     * 代入会话的到期时间
     */
    public static final String IMPERSONATION_EXPIRED_AT = "impersonation_expired_at";

    /**
     * 代入结束时的状态
     */
    public static final String END_STATUS = "end_status";

    /**
     * 只供平台排查的字段：实例、系统任务、代入会话、切换前的租户和数据库连接身份
     */
    private static final Set<String> PLATFORM_ONLY_KEYS = Set.of(
        "instance_id", "job_name", "impersonation_session_id", "from_tenant_id",
        "dbUser", "dbSessionUser", "dbApplication");

    /**
     * 已作为单独字段返回的键，租户工作区不在 context 中重复展示；代入成员按姓名返回，不再展示用户 ID
     */
    private static final Set<String> FIELD_KEYS = Set.of(
        "effective_user_id", EFFECTIVE_USER_NAME, SESSION_EXPIRED_AT, EXPIRED_AT, REVOKE_REASON,
        REPLACED_BY_SESSION_ID, REPLACED_SESSION_CLIENT_IP, REPLACED_SESSION_CREATED_AT,
        REVOKED_SESSION_COUNT, IMPERSONATION_EXPIRED_AT, END_STATUS);

    private LogContextPolicy() {
    }

    /**
     * 读取 context 中的文本字段，数字等其他类型按文本读取
     *
     * @param context context JSON 原文，可空
     * @param key     键名
     * @return {@link String} 字段值；context 为空、解析失败或没有该键时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public static String textOf(String context, String key) {
        return textOf(JsonUtils.toStringMap(context), key);
    }

    /**
     * 读取本条日志已解析的字段
     *
     * @param context 上下文键值
     * @param key     键名
     * @return {@link String} 非空字段值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static String textOf(Map<String, String> context, String key) {
        return StringUtils.defaultIfEmpty(context.get(key), null);
    }

    /**
     * 读取 context 中按 ISO-8601 写入的时刻
     *
     * @param context 已解析的上下文键值
     * @param key     键名
     * @return {@link Instant} 时刻；没有该键或格式不对时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public static Instant instantOf(Map<String, String> context, String key) {
        String text = textOf(context, key);
        if (text == null) {
            return null;
        }
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    /**
     * 读取 context 中的整数
     *
     * @param context 已解析的上下文键值
     * @param key     键名
     * @return {@link Integer} 整数；没有该键或不是整数时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public static Integer integerOf(Map<String, String> context, String key) {
        String text = textOf(context, key);
        if (text == null) {
            return null;
        }
        return Ints.tryParse(text);
    }

    /**
     * 登录日志中的会话到期时间：登录和刷新记新会话的到期时间，过期记录记会话原本的到期时间
     *
     * @param context 已解析的上下文键值
     * @return {@link Instant} 会话到期时间，可空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public static Instant sessionExpiredAtOf(Map<String, String> context) {
        Instant sessionExpiredAt = instantOf(context, SESSION_EXPIRED_AT);
        return ObjectUtils.getIfNull(sessionExpiredAt, () -> instantOf(context, EXPIRED_AT));
    }

    /**
     * 按查询范围返回可展示的 context：平台后台原样返回；租户工作区去掉平台排查字段和已单独返回的字段，
     * 无法解析的原文不返回
     *
     * @param context context JSON 原文，可空
     * @param scope   当前查询范围
     * @return {@link String} 可展示的 context，可能为 {@code {}} 或空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public static String visibleContext(String context, LogQueryScope scope) {
        if (scope.platformWorkspace() || StringUtils.isBlank(context)) {
            return context;
        }
        ObjectNode node = JsonUtils.toObjectNode(context);
        if (node == null) {
            return null;
        }
        PLATFORM_ONLY_KEYS.forEach(node::remove);
        FIELD_KEYS.forEach(node::remove);
        return JsonUtils.toJson(node);
    }
}
