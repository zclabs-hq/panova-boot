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

/**
 * 持久化到 sys_login_session.revoke_reason 的会话吊销原因
 * getValue() 的值须保持稳定，不随枚举常量重命名而变化
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@ContractEnum(dict = true)
public enum LoginSessionRevokeReason {

    /**
     * 用户主动退出登录
     */
    LOGOUT("LOGOUT"),

    /**
     * 强制下线：管理员在登录会话中下线，或用户在个人中心退出其他设备
     */
    KICKED("KICKED"),

    /**
     * 检测到旧刷新令牌被重复使用，撤销该用户的全部活跃会话
     */
    REUSE_DETECTED("REUSE_DETECTED"),

    /**
     * 同一登录端重新登录，顶掉该端的历史活跃会话
     */
    REPLACED("REPLACED"),

    /**
     * 租户被停用 / 归档，撤销其全部在线会话
     */
    TENANT_DISABLED("TENANT_DISABLED"),

    /**
     * 成员被移出租户，撤销其在该租户内的会话
     */
    TENANT_MEMBER_REMOVED("TENANT_MEMBER_REMOVED"),

    /**
     * 成员在租户内被禁用，撤销其在该租户内的会话
     */
    TENANT_MEMBER_DISABLED("TENANT_MEMBER_DISABLED"),

    /**
     * 用户主动修改密码或管理员重置其密码时，撤销该用户的活跃会话并作废刷新令牌
     */
    PASSWORD_CHANGED("PASSWORD_CHANGED");

    /**
     * 写入 {@code revoke_reason} 列的吊销原因
     */
    private final String code;

    /**
     * 初始化枚举值
     *
     * @param code 持久化值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    LoginSessionRevokeReason(String code) {
        this.code = code;
    }

}
