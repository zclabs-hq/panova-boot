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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.FileTemplateType;
import cn.zclabs.panova.modules.system.domain.enums.FileTemplateOrigin;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 文件模板分为导入、单据和数据三类，单据和数据模板按编码、语言和格式保存
 * <p>
 * 平台模板为默认值，租户同编码模板整组覆盖平台模板
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysFileTemplate extends BaseEntity {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 647025783809020923L;

    /**
     * 适用的业务模块
     */
    private String businessModule;

    /**
     * 适用的业务类型
     */
    private String businessType;

    /**
     * 模板类型
     */
    private FileTemplateType templateType;

    /**
     * 模板编码，同一工作区、同一业务、同一模板类型内标识一个模板，创建后不可修改
     */
    private String code;

    /**
     * 语言版本，例如 zh-CN、en-US
     */
    private String locale;

    /**
     * 模板名称，原文或 i18n 键
     */
    private String name;

    /**
     * 模板用途，原文或 i18n 键，可为空
     */
    private String description;

    /**
     * 导出模板的格式，导入模板为空
     */
    private FileFormat fileFormat;

    /**
     * 模板文件 ID，导出的 HTML、PDF 为空
     */
    private Long fileId;

    /**
     * 按模板类型和格式存放的配置，JSON 文本
     */
    private String config;

    /**
     * 存档文件，1 为开启
     */
    private Integer archiveFile;

    /**
     * 下拉顺序，升序
     */
    private Integer sort;

    /**
     * 状态，0 停用，1 启用
     */
    private Integer status;

    /**
     * 所属租户 ID，平台模板为空
     */
    private Long tenantId;

    /**
     * 逻辑删除标记
     */
    private Integer deleted;

    /**
     * 是否为平台模板
     *
     * @return {@code boolean} 不属于任何租户时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    public boolean isPlatform() {
        return tenantId == null;
    }

    /**
     * 记录的来源
     *
     * @return {@link FileTemplateOrigin} 来源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    public FileTemplateOrigin origin() {
        return isPlatform() ? FileTemplateOrigin.PLATFORM : FileTemplateOrigin.TENANT;
    }

    /**
     * 是否为导入模板
     *
     * @return {@code boolean} 导入模板时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public boolean isImport() {
        return templateType == FileTemplateType.IMPORT;
    }

    /**
     * 是否为单据模板
     *
     * @return {@code boolean} 单据模板时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public boolean isDocument() {
        return templateType == FileTemplateType.DOCUMENT;
    }

    /**
     * 是否为数据模板
     *
     * @return {@code boolean} 数据模板时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public boolean isDataset() {
        return templateType == FileTemplateType.DATASET;
    }

    /**
     * 是否已关联模板文件
     *
     * @return {@code boolean} 关联文件 ID 非空时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public boolean hasFile() {
        return fileId != null;
    }
}
