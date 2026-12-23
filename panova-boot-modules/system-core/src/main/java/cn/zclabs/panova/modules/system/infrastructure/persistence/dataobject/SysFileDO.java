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

package cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject;

import cn.zclabs.panova.infrastructure.datascope.DataScopeColumn;
import cn.zclabs.panova.infrastructure.datascope.DataScopeTable;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.modules.system.domain.constants.SystemDataResources;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 系统文件持久化映射
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
@Getter
@Setter
@TableName("sys_file")
@DataScopeTable(code = SystemDataResources.FILE, labelKey = "data-resource.system.file",
    unsupportedColumns = {DataScopeColumn.ORG, DataScopeColumn.DEPT},
    filterFields = {"fileType", "businessModule", "businessType", "storageCode"})
public class SysFileDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = -49758968915337677L;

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
    private Long sizeBytes;

    /**
     * 文件所在存储的标识，对应 sys_file_storage.code
     */
    private String storageCode;

    /**
     * 文件在存储内的相对路径，已包含配置前缀，读写时不再追加
     */
    private String objectKey;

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
