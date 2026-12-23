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

package cn.zclabs.panova.modules.system.api.user;

/**
 * 跨模块读取用户的手写签名，由 system-core 实现
 * <p>
 * 签名图片是文件模块的业务类型 system:signature，存放在平台工作区；更换或删除签名不删除旧文件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
public interface SysUserSignatureApi {

    /**
     * 读取用户当前签名的文件 ID，用于核对办理人提交的是否为本人当前签名
     *
     * @param userId 用户 ID
     * @return {@link Long} 当前签名的文件 ID；用户不存在、没有签名或签名文件已删除时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    Long getCurrentFileId(Long userId);
}
