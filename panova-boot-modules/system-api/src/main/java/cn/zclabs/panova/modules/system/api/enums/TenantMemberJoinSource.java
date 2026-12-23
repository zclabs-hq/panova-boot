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

package cn.zclabs.panova.modules.system.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;
import lombok.Getter;

import java.util.Objects;

/**
 * 租户成员的加入来源，用于判断当前租户对账号的维护权限
 * <p>
 * 受邀加入或由平台添加的成员按共享账号处理，租户无权重置其全局凭据或修改其登录方式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@ContractEnum(dict = true)
public enum TenantMemberJoinSource {

    /**
     * 账号由本租户管理员创建，是否独占还要核对账号的其他租户成员关系和平台角色
     */
    CREATED(0),

    /**
     * 已有账号接受邀请后加入租户
     */
    INVITED(1),

    /**
     * 平台后台将已有账号加入租户
     */
    PLATFORM(2);

    /**
     * 加入来源的存储值
     */
    private final int code;

    /**
     * 登记加入来源的整数协议值
     *
     * @param code 持久化值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    TenantMemberJoinSource(int code) {
        this.code = code;
    }

    /**
     * 判断给定值是否匹配当前来源
     *
     * @param source 来源值
     * @return {@code boolean} true 表示匹配
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public boolean matches(Integer source) {
        return Objects.equals(this.code, source);
    }
}
