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

/**
 * 附件上传方式，由准备接口按当前工作区的上传存储决定，前端据此选择上传路径
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
@ContractEnum
public enum FileUploadMode {

    /**
     * 后端接收：前端用 multipart 上传并带上任务 ID，文件随上传登记
     */
    SERVER,

    /**
     * 浏览器直传：前端按预签名地址直接写入存储，整批结束后确认登记
     */
    PRESIGNED_PUT
}
