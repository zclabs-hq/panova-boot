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

package cn.zclabs.panova.modules.system.application.dto.auth;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.util.Collection;

/**
 * 登录会话分页查询请求对象：管理端在线设备页按用户、终端和状态过滤会话
 * 平台仅看平台会话，租户仅看本租户会话，查询范围由服务端统一注入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@Setter
@Schema(title = "登录会话分页查询请求", description = "用于按条件分页查询登录会话列表。")
public class SysLoginSessionQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = -5229498152968074990L;

    /**
     * 会话所属用户ID（精确）
     */
    @Schema(title = "会话所属用户 ID", description = "按会话所属用户的唯一标识进行精确筛选。", example = "1888888888888888888")
    private Long userId;

    /**
     * 会话归属人关键字（账号 / 真实姓名 / 昵称，模糊匹配）；应用服务据此解析出用户ID集合再注入 {@code userIdIn}
     */
    @Schema(title = "会话归属人", description = "会话归属人关键字（账号/姓名/昵称模糊匹配）。", example = "张三")
    private String keyword;

    /**
     * 会话归属用户ID集合（内部使用）；由应用服务按 {@code keyword} 解析后回填，仓储据此追加 in 过滤，非客户端直传
     */
    @Schema(hidden = true)
    private Collection<Long> userIdIn;

    /**
     * 登录端类型：WEB / MOBILE_APP / PDA_APP
     */
    @Schema(title = "登录端类型", description = "登录端类型：WEB / MOBILE_APP / PDA_APP。", example = "WEB")
    private String loginDevice;

    /**
     * 会话状态：1-ACTIVE 0-REVOKED 2-EXPIRED
     */
    @Schema(title = "会话状态", description = "会话状态：1 表示 ACTIVE，0 表示 REVOKED，2 表示 EXPIRED。", example = "1")
    private Integer status;
}
