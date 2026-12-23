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

import cn.zclabs.panova.modules.system.api.enums.FileUploadMode;
import lombok.Builder;

import java.time.Instant;
import java.util.List;

/**
 * 上传任务的输入，保存在 sys_task.payload；只记对象键，不记预签名地址
 *
 * @param mode        上传方式
 * @param storageCode 本批文件写入的存储
 * @param category    附件类型，可为空
 * @param preparedAt  准备时间，到期清理时只在此后登记的文件中核对对象键
 * @param items       本批文件，按提交顺序编号；准备时不合格的文件也在其中，带不合格原因
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Builder
public record SysFileUploadPayloadDTO(FileUploadMode mode, String storageCode, String category, Instant preparedAt,
                                      List<Item> items) {

    /**
     * 准备阶段的一个文件
     *
     * @param index     批内序号，从 0 开始
     * @param name      原始文件名
     * @param extension 小写扩展名，不合格时可为空
     * @param mimeType  按扩展名确定的内容类型，不合格时为空
     * @param size      声明的字节数
     * @param objectKey 直传时预先生成的对象键；后端接收或不合格时为空
     * @param reason    不合格原因，合格时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    @Builder
    public record Item(int index, String name, String extension, String mimeType, long size, String objectKey,
                       String reason) {

        /**
         * 准备阶段是否合格
         *
         * @return {@code boolean} 没有不合格原因时为 true
         * @author payne.zhuang
         * @since 1.0.0 - 2026-08-22
         */
        public boolean accepted() {
            return reason == null;
        }
    }
}
