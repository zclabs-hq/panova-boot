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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;

/**
 * 登录身份领域实体
 * <p>
 * 各登录方式（账号 / 手机号 / 邮箱 / 第三方）统一关联全局用户并集中保存凭据密文；本实体不含 {@code tenant_id}，
 * 平台或租户身份由 {@code sys_tenant_user} 的成员关系决定，与登录方式无关；邮箱、手机号只在用户完成验证后写入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Getter
@Setter
@SuperBuilder
public class SysIdentity extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 2924166691216485799L;

    /**
     * 用户ID，关联 sys_user.id
     */
    private Long userId;

    /**
     * 登录身份类型
     */
    private IdentityType identityType;

    /**
     * 登录标识：账号原样保存，邮箱为小写，手机号为 E.164 格式
     */
    private String identifier;

    /**
     * 第三方账号昵称；邮箱、手机号为空
     */
    private String displayName;

    /**
     * 第三方平台附加标识，JSON 对象，只用于展示和排查
     */
    private String extra;

    /**
     * 凭据密文：账号密码登录存 BCrypt 哈希，免密类可为空，不存任何明文
     */
    private String credential;

    /**
     * 是否已验证：0-未验证 1-已验证（手机号/邮箱适用，账号登录恒为 1）
     */
    private Integer verifiedFlag;

    /**
     * 完成验证或绑定的时间
     */
    private Instant verifiedAt;

    /**
     * 身份状态：0-禁用 1-启用
     */
    private Integer status;

    /**
     * 判断登录身份是否启用
     *
     * @return {@code boolean} true 表示启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public boolean isEnabled() {
        return CommonStatus.ENABLED.matches(this.status);
    }

    /**
     * 判断登录身份是否已验证
     *
     * @return {@code boolean} true 表示已验证
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public boolean isVerified() {
        return FlagUtils.isTrue(this.verifiedFlag);
    }
}
