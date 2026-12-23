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

package cn.zclabs.panova.modules.system.controller.vo.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 当前用户的手写签名及账号乐观锁版本
 *
 * @param fileId    签名图片的文件 ID，同意审批时作为签名文件 ID 提交；无签名时为空
 * @param updatedAt 签名的保存时间，即签名文件的登记时间；无签名时为空
 * @param version   用户账号主记录乐观锁版本号，首次无签名也返回
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@Builder
@Schema(title = "我的签名", description = "当前用户正在使用的手写签名及账号版本号，没有签名时仅 fileId/updatedAt 为空。")
public record SysUserSignatureVO(
    @Schema(title = "签名文件 ID", example = "2000000000000000001") Long fileId,
    @Schema(title = "更新时间", description = "最近一次保存签名的时间。") Instant updatedAt,
    @Schema(title = "账号版本号", description = "用户账号乐观锁版本号。", example = "0") Integer version)
    implements Serializable {

    /**
     * 序列化版本号
     */
    @Serial
    private static final long serialVersionUID = 6148237955120934817L;
}
