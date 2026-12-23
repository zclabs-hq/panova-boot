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

import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.mybatis.JsonbStringTypeHandler;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;

/**
 * 单据模板持久化映射，对应 sys_file_template
 * <p>
 * 同表保存平台与租户行，不经过租户拦截器，仓储按工作区显式限定；记录字段变更，用于追查谁替换了模板文件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Getter
@Setter
@ChangeTracked
@TenantIgnoreTable
@TableName("sys_file_template")
public class SysFileTemplateDO extends BaseDO {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 5265843744730696628L;

    /**
     * 适用的业务模块
     */
    private String businessModule;

    /**
     * 适用的业务类型
     */
    private String businessType;

    /**
     * 模板类型，IMPORT、DOCUMENT 或 DATASET
     */
    private String templateType;

    /**
     * 模板编码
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
     * 模板用途，原文或 i18n 键
     */
    private String description;

    /**
     * 导出模板的格式，HTML、XLSX、DOCX、PDF 或 CSV；导入模板为空
     */
    private String fileFormat;

    /**
     * 模板文件 ID，导入模板未提供样例或单据模板采用 HTML、PDF 格式时为空
     */
    private Long fileId;

    /**
     * 按模板类型和格式存放的配置
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String config;

    /**
     * 存档文件，1 为开启
     */
    private Integer archiveFile;

    /**
     * 下拉顺序
     */
    private Integer sort;

    /**
     * 状态，0 停用，1 启用
     */
    private Integer status;
}
