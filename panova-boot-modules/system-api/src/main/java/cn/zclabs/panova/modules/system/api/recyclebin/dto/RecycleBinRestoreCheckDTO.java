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

package cn.zclabs.panova.modules.system.api.recyclebin.dto;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 业务记录恢复前校验结果
 *
 * @param restorable  是否允许恢复
 * @param messageKey  拒绝恢复时的国际化提示键，允许恢复时为空
 * @param messageArgs 拒绝提示的格式化参数列表
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public record RecycleBinRestoreCheckDTO(
    boolean restorable,
    String messageKey,
    List<Object> messageArgs
) {

    /**
     * 规范化参数列表，避免外部修改或空引用
     */
    public RecycleBinRestoreCheckDTO {
        messageArgs = messageArgs == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(messageArgs));
    }

    /**
     * 构造允许恢复的校验结果
     *
     * @return {@link RecycleBinRestoreCheckDTO} 通过校验的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static RecycleBinRestoreCheckDTO ok() {
        return new RecycleBinRestoreCheckDTO(true, null, List.of());
    }

    /**
     * 构造拒绝恢复的校验结果
     *
     * @param messageKey  拒绝原因的国际化键
     * @param messageArgs 提示格式化参数
     * @return {@link RecycleBinRestoreCheckDTO} 拒绝恢复的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static RecycleBinRestoreCheckDTO reject(String messageKey, Object... messageArgs) {
        return new RecycleBinRestoreCheckDTO(false, messageKey,
            messageArgs == null ? List.of() : Arrays.asList(messageArgs));
    }
}
