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

package cn.zclabs.panova.modules.system.controller.vo.file;

import cn.zclabs.panova.modules.system.api.enums.FileUploadMode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 准备上传的结果：上传任务、上传方式和逐个文件的上传地址；响应不缓存，地址不写日志
 *
 * @param taskId    上传任务 ID，上传期间据此发送心跳，结束后据此确认
 * @param mode      上传方式
 * @param expiresAt 预签名地址的到期时间，后端接收时为空
 * @param files     逐个文件的准备结果，按批内序号排列
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
@Builder
public record SysFileUploadPrepareVO(Long taskId, FileUploadMode mode, Instant expiresAt, List<Item> files) {

    /**
     * 一个文件的准备结果
     *
     * @param index   批内序号，从 0 开始
     * @param url     直传地址，后端接收或不合格时为空
     * @param headers 直传时必须携带的请求头
     * @param reason  不合格原因，合格时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    @Builder
    @Schema(name = "SysFileUploadPrepareVO.Item")
    public record Item(int index, String url, Map<String, String> headers, String reason) {
    }
}
