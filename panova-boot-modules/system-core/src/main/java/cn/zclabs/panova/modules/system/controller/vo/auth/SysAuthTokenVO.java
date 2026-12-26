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

package cn.zclabs.panova.modules.system.controller.vo.auth;

import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * 登录态令牌响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Getter
@Setter
@Builder
@Schema(title = "登录令牌", description = "登录成功后签发的访问令牌、刷新令牌和有效期信息。")
public class SysAuthTokenVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 2918374650192837465L;

    /**
     * 访问令牌（JWT）
     */
    @Schema(title = "访问令牌", description = "Access Token（JWT，用于接口鉴权）。", example = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxIn0.abc123")
    private String accessToken;

    /**
     * 刷新令牌
     */
    @Schema(title = "刷新令牌", description = "Refresh Token（用于刷新 Access Token）。", example = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxIn0.refresh456")
    private String refreshToken;

    /**
     * 当前登录身份类型，取 {@link WorkspaceType} 的 code；成功登录、选择或切换租户后返回平台或租户，待选择租户时为空
     */
    @Schema(title = "工作区类型", description = "登录后进入的工作区：1 表示平台后台，2 表示租户工作区；尚未选择租户时为空。", example = "2")
    private Integer contextType;

    /**
     * 本次正式登录前最近一次成功登录的记录，首次登录时为空
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(title = "上次登录记录", description = "仅在正式登录成功且存在上次登录记录时返回。")
    private PreviousLogin previousLogin;

    /**
     * 是否需要选择租户：多租户成员首登为 {@code true}，此时正式令牌为空，仅返回 {@code preAuthToken} 与 {@code tenantOptions}
     */
    @Schema(title = "是否需要选择租户", description = "是否需要选择租户（多租户成员首登为 true）。", example = "false")
    private boolean requireTenantSelection;

    /**
     * 预登录令牌：仅 {@code requireTenantSelection = true} 时返回，短期有效、一次性使用，仅用于调用 {@code select-tenant}
     */
    @Schema(title = "预登录令牌", description = "预登录令牌（仅多租户成员首登返回，用于 select-tenant）。")
    private String preAuthToken;

    /**
     * 可选择的租户列表，仅 {@code requireTenantSelection = true} 时返回
     */
    @Schema(title = "可选择的租户列表", description = "可选择的租户列表（仅多租户成员首登返回）。")
    private List<TenantOption> tenantOptions;

    /**
     * 是否需要绑定已有账号：扫码的平台账号还没有绑定时为 {@code true}，此时正式令牌为空，仅返回待绑定信息
     */
    @Schema(title = "是否需要绑定账号", description = "扫码的平台账号还没有绑定时为 true，用户登录已有账号时携带 bindToken 完成绑定。", example = "false")
    private boolean requireBinding;

    /**
     * 待绑定令牌：仅 {@code requireBinding = true} 时返回，5 分钟内有效，绑定成功后失效
     */
    @Schema(title = "待绑定令牌", description = "登录已有账号时放在 bindToken 中提交，登录成功后完成绑定。")
    private String bindToken;

    /**
     * 待绑定的扫码平台，仅 {@code requireBinding = true} 时返回
     */
    @Schema(title = "待绑定平台", description = "扫码使用的平台，取值 WECOM、FEISHU 或 DINGTALK。", example = "FEISHU")
    private IdentityType bindIdentityType;

    /**
     * 待绑定的平台账号昵称，仅 {@code requireBinding = true} 时返回，平台没有返回昵称时为空
     */
    @Schema(title = "待绑定账号昵称", description = "让用户确认扫码的是自己的平台账号。", example = "张三")
    private String bindDisplayName;

    /**
     * 正式登录前最近一次成功登录的时间、IP 和归属地
     *
     * @param loginTime   上次登录时间
     * @param loginIp     上次登录 IP
     * @param loginRegion 上次登录 IP 的归属地，查不到时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Schema(name = "SysAuthTokenVO.PreviousLogin", title = "上次登录")
    public record PreviousLogin(
        @Schema(title = "登录时间", example = "2026-11-18T10:42:00Z") Instant loginTime,
        @Schema(title = "登录 IP", example = "1.1.1.1") String loginIp,
        @JsonInclude(JsonInclude.Include.NON_EMPTY)
        @Schema(title = "IP 归属地", example = "Australia|Queensland|Brisbane") String loginRegion
    ) implements Serializable {

        @Serial
        private static final long serialVersionUID = 4429236013250523674L;
    }

    /**
     * 租户选择项响应对象：多租户成员首次登录时返回，供前端渲染选择租户列表
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Getter
    @Setter
    @Builder
    @Schema(name = "SysAuthTokenVO.TenantOption", title = "租户选择项", description = "登录后可进入租户的标识、名称和当前选中状态。")
    public static class TenantOption implements Serializable {

        @Serial
        private static final long serialVersionUID = 3947105826401739285L;

        /**
         * 租户ID
         */
        @Schema(title = "租户 ID", description = "用于标识租户的唯一编号。", example = "1888888888888888888")
        private Long tenantId;

        /**
         * 租户名称
         */
        @Schema(title = "租户名称", description = "用于展示和识别租户的名称。", example = "示例租户")
        private String tenantName;

        /**
         * 是否当前会话所在租户；仅登录后查询可进入租户列表时有意义
         * 登录候选场景内部置 null，但受全局空值序列化约定影响，对外统一输出为 {@code false}
         */
        @Schema(title = "是否当前所在租户", description = "该租户是否为用户当前进入的租户。", example = "true")
        private Boolean current;
    }
}
