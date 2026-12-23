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

package cn.zclabs.panova.modules.system.application.dto.file;

import cn.zclabs.panova.modules.system.controller.vo.file.SysFileUploadPrepareVO;
import lombok.Builder;

import java.time.Instant;
import java.util.List;

/**
 * 一批文件的准备结果：写入上传任务的输入，以及返回给浏览器的逐个结果
 *
 * @param payload   上传任务的输入，只含对象键
 * @param files     返回给浏览器的逐个结果，含预签名地址
 * @param expiresAt 预签名地址的到期时间，后端接收时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
@Builder
public record SysFileUploadPreparationDTO(SysFileUploadPayloadDTO payload, List<SysFileUploadPrepareVO.Item> files,
                                          Instant expiresAt) {

    /**
     * 本批是否有准备阶段合格的文件
     *
     * @return {@code boolean} 至少一个文件合格时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    public boolean hasAccepted() {
        return payload.items().stream().anyMatch(SysFileUploadPayloadDTO.Item::accepted);
    }
}
