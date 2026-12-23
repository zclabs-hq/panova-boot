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

package cn.zclabs.panova.common.enums;

import lombok.Getter;
import org.jetbrains.annotations.PropertyKey;

/**
 * 五位业务结果码，前三位表示 HTTP 语义，后两位分别表示产品域和域内序号；已下线编号不再复用
 * 接口文案通过 messageKey 翻译，实际 HTTP 状态由 Web 层映射
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@Getter
@ContractEnum
public enum ResultCode {

    /**
     * 成功，接口调用成功且业务执行成功
     */
    SUCCESS(20000, "common.success"),

    /**
     * 请求参数错误
     */
    BAD_REQUEST(40000, "common.bad-request"),

    /**
     * 请求参数未通过校验
     */
    PARAM_INVALID(40001, "common.param-invalid"),

    /**
     * 账号或密码校验失败
     */
    LOGIN_FAILED(40002, "auth.login.failed"),

    /**
     * 验证码无效或已过期
     */
    CAPTCHA_INVALID(40003, "auth.captcha.invalid"),

    /**
     * 账号没有可进入的租户
     */
    NO_TENANT_ACCESS(40006, "auth.login.tenant.unavailable"),

    /**
     * 记录已被其他操作修改，需要重新读取后提交
     */
    CONCURRENT_UPDATE(40008, "common.data.concurrent-update"),

    /**
     * 创建租户成员时发现登录账号已存在，响应提示发出加入邀请并省略已有账号资料
     */
    ACCOUNT_EXISTS_INVITABLE(40009, "system.tenant-user.account.exists-invitable"),

    /**
     * 登录失败次数达到阈值，本次登录要先通过行为验证码；前端按此编码弹出验证码，不解析文案
     */
    CAPTCHA_REQUIRED(40010, "auth.captcha.required"),

    /**
     * 身份验证已失效或不属于当前会话；前端按此编码回到验证身份步骤，不解析文案
     */
    STEP_UP_REQUIRED(40011, "auth.step-up.required"),

    /**
     * 重复提交，短时间内同一防重请求已受理
     */
    REPEAT_SUBMIT(40012, "common.repeat-submit"),

    /**
     * 当前没有进行中的代入；前端按此编码视为已退出，不解析文案
     */
    IMPERSONATION_NOT_ACTIVE(40013, "system.impersonation.not-active"),

    /**
     * 未授权
     */
    UNAUTHORIZED(40101, "auth.session.unauthorized"),

    /**
     * 当前登录会话不存在
     */
    SESSION_NOT_FOUND(40102, "auth.session.not-found"),

    /**
     * 访问令牌已过期
     */
    ACCESS_TOKEN_EXPIRED(40103, "auth.token.access.expired"),

    /**
     * 访问令牌校验失败或已失效
     */
    ACCESS_TOKEN_INVALID(40104, "auth.token.access.invalid"),

    /**
     * 访问令牌格式不符合要求
     */
    ACCESS_TOKEN_FORMAT_INVALID(40105, "auth.token.access.format-invalid"),

    /**
     * 刷新令牌无效
     */
    REFRESH_TOKEN_INVALID(40107, "auth.token.refresh.invalid"),

    /**
     * 账号已被停用
     */
    ACCOUNT_DISABLED(40108, "auth.login.account.disabled"),

    /**
     * 当前会话已被主动下线
     */
    SESSION_KICKED(40109, "auth.session.kicked"),

    /**
     * 当前会话已被其他登录替换
     */
    SESSION_REPLACED(40110, "auth.session.replaced"),

    /**
     * 4030x 功能权限；{@link #DATA_PERMISSION_DENIED} 是泛化的数据访问拒绝，不是行级 DataScope
     */
    FORBIDDEN(40300, "common.forbidden"),

    /**
     * 当前用户没有接口操作权限
     */
    API_PERMISSION_DENIED(40301, "common.permission.api-denied"),

    /**
     * 目标数据不在当前用户的可操作范围内
     */
    DATA_PERMISSION_DENIED(40303, "common.permission.data-denied"),

    /**
     * 当前用户无权进入目标租户
     */
    TENANT_ACCESS_DENIED(40304, "auth.tenant.access-denied"),

    /**
     * 4032x 行级数据权限；当前数据权限无法满足本次操作
     */
    DATA_SCOPE_RUNTIME_DENIED(40321, "system.data-scope.runtime.denied"),

    /**
     * 资源不存在
     */
    NOT_FOUND(40400, "common.not-found"),

    /**
     * 请求过于频繁，当前限流窗口内的调用次数已达上限
     */
    RATE_LIMIT_EXCEEDED(42900, "common.rate-limit.exceeded"),

    /**
     * 当前用户在本实例的站内实时提醒连接数已达上限
     */
    SSE_CONNECTION_LIMIT(42901, "message.inbox.connection-limit"),

    /**
     * 系统错误
     */
    INTERNAL_ERROR(50000, "common.internal-error"),

    /**
     * Executor 终止命令或完成状态回写的结果尚未确认
     */
    JOB_KILL_OUTCOME_UNKNOWN(50010, "job.management.pending"),

    /**
     * 认证或限流依赖的服务暂不可用，请求未处理
     */
    SERVICE_UNAVAILABLE(50300, "common.service-unavailable");

    /**
     * 业务码除以该值得到前 3 位的 HTTP 语义段
     */
    private static final int HTTP_SEGMENT_DIVISOR = 100;

    /**
     * 未登录段
     */
    private static final int UNAUTHORIZED_SEGMENT = 401;

    /**
     * 无权限段
     */
    private static final int FORBIDDEN_SEGMENT = 403;

    /**
     * 对外返回的业务结果码
     */
    private final int code;

    /**
     * 结果默认文案对应的国际化消息键
     */
    private final String messageKey;

    /**
     * 登记稳定业务码及国际化消息键
     *
     * @param code       对外业务结果码，与 HTTP 状态独立
     * @param messageKey 国际化资源中的消息键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    ResultCode(int code, @PropertyKey(resourceBundle = "i18n.messages") String messageKey) {
        this.code = code;
        this.messageKey = messageKey;
    }

    /**
     * 是否属于 401 段，即未登录或登录已失效
     * 按编码规则只看前 3 位，模块自定义的同段业务码也能识别
     *
     * @param code 业务结果码
     * @return {@code boolean} 属于 401 段为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static boolean isUnauthorizedCode(int code) {
        return code / HTTP_SEGMENT_DIVISOR == UNAUTHORIZED_SEGMENT;
    }

    /**
     * 是否属于 403 段，即已登录但没有权限
     * 按编码规则只看前 3 位，模块自定义的同段业务码也能识别
     *
     * @param code 业务结果码
     * @return {@code boolean} 属于 403 段为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static boolean isForbiddenCode(int code) {
        return code / HTTP_SEGMENT_DIVISOR == FORBIDDEN_SEGMENT;
    }

}
