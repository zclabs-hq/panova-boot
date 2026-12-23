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

import java.util.Arrays;

/**
 * 回收站记录状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@ContractEnum(dict = true)
public enum RecycleBinStatus {

    /**
     * 可恢复，等待人工恢复或到期清理
     */
    RECYCLABLE(0),

    /**
     * 已恢复，原业务记录已还原
     */
    RESTORED(1),

    /**
     * 已彻底清理，原业务记录已物理删除
     */
    PURGED(2);

    /**
     * 接口与数据库共用的状态值
     */
    private final int code;

    /**
     * 登记回收站状态的整数协议值
     *
     * @param code 状态整数协议值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    RecycleBinStatus(int code) {
        this.code = code;
    }

    /**
     * 根据整数协议值查找回收站状态
     *
     * @param code 状态整数协议值
     * @return {@link RecycleBinStatus} 状态枚举；未匹配时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static RecycleBinStatus of(Integer code) {
        if (code == null) {
            return null;
        }
        return Arrays.stream(values())
            .filter(status -> status.code == code)
            .findFirst()
            .orElse(null);
    }
}
