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

import cn.zclabs.panova.common.core.BaseVO;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 文件列表和详情使用的信息，不返回文件在存储内的路径
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@Getter
@Setter
@SuperBuilder
public class SysFileVO extends BaseVO {
    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 4787358674466541022L;

    /**
     * 文件名
     */
    private String originalName;

    /**
     * 文件扩展名，小写且不含点号
     */
    private String extension;

    /**
     * 服务端校验后的文件内容类型
     */
    private String mimeType;

    /**
     * 文件分类
     */
    private String fileType;

    /**
     * 原文件大小，单位为字节
     */
    private long sizeBytes;

    /**
     * 文件所在存储的标识，对应 sys_file_storage.code
     */
    private String storageCode;

    /**
     * 文件所属业务模块，可为空
     */
    private String businessModule;

    /**
     * 文件所属业务类型，可为空
     */
    private String businessType;

    /**
     * 关联的业务记录 ID，可为空
     */
    private Long businessId;

    /**
     * 关联的业务单号，用于展示和搜索，可为空
     */
    private String businessNo;

    /**
     * 附件类型，保存业务声明的枚举名；业务没有声明附件类型时为空
     */
    private String category;
}
