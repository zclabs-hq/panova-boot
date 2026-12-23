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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportPurpose;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileTemplateCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileTemplateUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysAvailableTemplateVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileTemplateVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysImportPurposeVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysFileTemplate;
import cn.zclabs.panova.modules.system.domain.valueobject.DatasetTemplateConfig;
import cn.zclabs.panova.modules.system.domain.valueobject.ExportTemplateConfig;
import cn.zclabs.panova.modules.system.domain.valueobject.ImportTemplateConfig;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysFileTemplateDO;
import org.apache.commons.lang3.StringUtils;
import org.mapstruct.*;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 文件模板对象转换
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-13
 */
@Mapper(config = MapStructConfiguration.class, imports = {FlagUtils.class, CommonStatus.class, StringUtils.class, List.class})
public interface SysFileTemplateAssembler {

    /**
     * 领域对象转持久化对象
     *
     * @param entity 模板
     * @return {@link SysFileTemplateDO} 持久化对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    SysFileTemplateDO toDO(SysFileTemplate entity);

    /**
     * 持久化对象转领域对象
     *
     * @param data 持久化对象
     * @return {@link SysFileTemplate} 模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    SysFileTemplate toEntity(SysFileTemplateDO data);

    /**
     * 新建请求转模板，排序缺省 0、状态缺省启用、存档缺省关闭；文件在保存后绑定
     *
     * @param dto      新建请求
     * @param locale   规范化后的语言版本
     * @param tenantId 当前工作区租户，平台为 null
     * @param config   已校验的配置 JSON
     * @return {@link SysFileTemplate} 新模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "businessModule", source = "dto.businessModule")
    @Mapping(target = "businessType", source = "dto.businessType")
    @Mapping(target = "templateType", source = "dto.templateType")
    @Mapping(target = "code", source = "dto.code")
    @Mapping(target = "locale", source = "locale")
    @Mapping(target = "name", source = "dto.name")
    @Mapping(target = "description", source = "dto.description")
    @Mapping(target = "fileFormat", source = "dto.fileFormat")
    @Mapping(target = "fileId", source = "dto.fileId")
    @Mapping(target = "config", source = "config")
    @Mapping(target = "archiveFile", source = "dto.archiveFile", defaultValue = "0")
    @Mapping(target = "sort", source = "dto.sort", defaultValue = "0")
    @Mapping(target = "status", source = "dto.status", defaultExpression = "java(CommonStatus.ENABLED.getCode())")
    @Mapping(target = "tenantId", source = "tenantId")
    SysFileTemplate toNewEntity(SysFileTemplateCreateDTO dto, String locale, Long tenantId, String config);

    /**
     * 以继承的模板记录为基础另存到当前工作区，文件由调用方复制后再写入
     *
     * @param source   继承的平台记录
     * @param tenantId 当前工作区租户，平台为 null
     * @param config   本工作区保存的配置 JSON
     * @return {@link SysFileTemplate} 尚未保存的新记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "businessModule", source = "source.businessModule")
    @Mapping(target = "businessType", source = "source.businessType")
    @Mapping(target = "templateType", source = "source.templateType")
    @Mapping(target = "code", source = "source.code")
    @Mapping(target = "locale", source = "source.locale")
    @Mapping(target = "name", source = "source.name")
    @Mapping(target = "description", source = "source.description")
    @Mapping(target = "fileFormat", source = "source.fileFormat")
    @Mapping(target = "config", source = "config")
    @Mapping(target = "archiveFile", source = "source.archiveFile", defaultValue = "0")
    @Mapping(target = "sort", source = "source.sort", defaultValue = "0")
    @Mapping(target = "status", source = "source.status", defaultExpression = "java(CommonStatus.ENABLED.getCode())")
    @Mapping(target = "tenantId", source = "tenantId")
    SysFileTemplate toWorkspaceCopy(SysFileTemplate source, Long tenantId, String config);

    /**
     * 修改请求写入模板，业务、模板类型、编码、语言和格式不变，配置由调用方另行写入
     *
     * @param dto    修改请求
     * @param entity 已读取的模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "name", source = "name")
    @Mapping(target = "description", source = "description")
    @Mapping(target = "fileId", source = "fileId", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "archiveFile", source = "archiveFile")
    @Mapping(target = "sort", source = "sort")
    @Mapping(target = "status", source = "status")
    @Mapping(target = "version", source = "version")
    void updateEntity(SysFileTemplateUpdateDTO dto, @MappingTarget SysFileTemplate entity);

    /**
     * 从新建或预览请求中提取导入模板配置
     *
     * @param dto 新建或预览请求
     * @return {@link ImportTemplateConfig} 导入配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    ImportTemplateConfig toImportConfig(SysFileTemplateCreateDTO dto);

    /**
     * 从修改请求中提取导入模板配置
     *
     * @param dto 修改请求
     * @return {@link ImportTemplateConfig} 导入配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    ImportTemplateConfig toImportConfig(SysFileTemplateUpdateDTO dto);

    /**
     * 从新建或预览请求中提取数据模板配置，时间字段为空白时按未设置处理
     *
     * @param dto 新建或预览请求
     * @return {@link DatasetTemplateConfig} 数据配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Mapping(target = "timeField", expression = "java(StringUtils.trimToNull(dto.timeField()))")
    DatasetTemplateConfig toDatasetConfig(SysFileTemplateCreateDTO dto);

    /**
     * 从修改请求中提取数据模板配置，时间字段为空白时按未设置处理
     *
     * @param dto 修改请求
     * @return {@link DatasetTemplateConfig} 数据配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Mapping(target = "timeField", expression = "java(StringUtils.trimToNull(dto.timeField()))")
    DatasetTemplateConfig toDatasetConfig(SysFileTemplateUpdateDTO dto);

    /**
     * 按当前语言翻译导入用途名称，保留该用途支持的文件格式
     *
     * @param purpose 导入用途
     * @return {@link SysImportPurposeVO} 用途选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Mapping(target = "label", source = "nameKey", qualifiedByName = "translate")
    @Mapping(target = "supportedFormats", expression = "java(purpose.supportedFormats())")
    SysImportPurposeVO toImportPurposeVO(ImportPurpose purpose);

    /**
     * 组装导入模板选项，是否配置样例文件以模板记录中的文件 ID 为准
     *
     * @param template      导入模板
     * @param file          可读取的样例文件，允许为空
     * @param config        导入配置
     * @param importPurpose 关联用途，未注册时为空
     * @return {@link SysAvailableTemplateVO} 可用模板及生效的导入限制
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Mapping(target = "id", source = "template.id")
    @Mapping(target = "templateType", constant = "IMPORT")
    @Mapping(target = "code", source = "template.code")
    @Mapping(target = "name", source = "template.name", qualifiedByName = "translate")
    @Mapping(target = "description", source = "template.description", qualifiedByName = "translate")
    @Mapping(target = "purposeName", expression = "java(purposeName(importPurpose))")
    @Mapping(target = "scope", source = "importPurpose.scope")
    @Mapping(target = "allowedFormats", expression = "java(allowedFormats(config))")
    @Mapping(target = "maxFiles", source = "config.maxFiles")
    @Mapping(target = "maxFileMb", expression = "java(config.effectiveMaxFileMb())")
    @Mapping(target = "headerRow", expression = "java(headerRow(config))")
    @Mapping(target = "hasSampleFile", expression = "java(template.hasFile())")
    @Mapping(target = "archiveFile", expression = "java(FlagUtils.isTrue(template.getArchiveFile()))")
    @Mapping(target = "fileName", source = "file.originalName")
    @Mapping(target = "fileSize", source = "file.sizeBytes")
    @Mapping(target = "customFields", ignore = true)
    @Mapping(target = "timeFields", ignore = true)
    @Mapping(target = "variants", expression = "java(List.of())")
    SysAvailableTemplateVO toAvailableImport(SysFileTemplate template, SysFile file, ImportTemplateConfig config,
                                             ImportPurpose importPurpose);

    /**
     * 按模板类型展开配置，并翻译模板名称、说明和导入用途
     *
     * @param entity        模板
     * @param file          模板文件，未关联或无法读取时为空
     * @param exportConfig  单据模板配置，非单据模板时为空
     * @param importConfig  导入模板配置，非导入模板时为空
     * @param datasetConfig 数据模板配置，非数据模板时为空
     * @param importPurpose 导入用途声明，非导入模板或用途已下线时为空
     * @return {@link SysFileTemplateVO} 模板视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Mapping(target = "id", source = "entity.id")
    @Mapping(target = "businessModule", source = "entity.businessModule")
    @Mapping(target = "businessType", source = "entity.businessType")
    @Mapping(target = "templateType", source = "entity.templateType")
    @Mapping(target = "code", source = "entity.code")
    @Mapping(target = "locale", source = "entity.locale")
    @Mapping(target = "name", source = "entity.name")
    @Mapping(target = "displayName", source = "entity.name", qualifiedByName = "translate")
    @Mapping(target = "description", source = "entity.description")
    @Mapping(target = "displayDescription", source = "entity.description", qualifiedByName = "translate")
    @Mapping(target = "fileFormat", source = "entity.fileFormat")
    @Mapping(target = "fileId", source = "entity.fileId")
    @Mapping(target = "fileName", source = "file.originalName")
    @Mapping(target = "fileSize", source = "file.sizeBytes")
    @Mapping(target = "source", source = "exportConfig.source")
    @Mapping(target = "html", source = "exportConfig.html")
    @Mapping(target = "page", source = "exportConfig.page")
    @Mapping(target = "customFields", source = "exportConfig.customFields")
    @Mapping(target = "purpose", source = "importConfig.purpose")
    @Mapping(target = "purposeName", expression = "java(purposeName(importPurpose))")
    @Mapping(target = "importScope", expression = "java(importScope(importPurpose))")
    @Mapping(target = "allowedFormats", expression = "java(allowedFormats(importConfig))")
    @Mapping(target = "maxFiles", source = "importConfig.maxFiles")
    @Mapping(target = "maxFileMb", source = "importConfig.maxFileMb")
    @Mapping(target = "maxRows", source = "importConfig.maxRows")
    @Mapping(target = "headerRow", expression = "java(headerRow(importConfig))")
    @Mapping(target = "columns", expression = "java(datasetColumns(datasetConfig))")
    @Mapping(target = "timeField", source = "datasetConfig.timeField")
    @Mapping(target = "maxSpanDays", source = "datasetConfig.maxSpanDays")
    @Mapping(target = "archiveFile", expression = "java(FlagUtils.isTrue(entity.getArchiveFile()))")
    @Mapping(target = "sort", source = "entity.sort")
    @Mapping(target = "status", source = "entity.status")
    @Mapping(target = "origin", expression = "java(entity.origin())")
    @Mapping(target = "updatedByName", source = "entity.updatedByName")
    @Mapping(target = "updatedAt", source = "entity.updatedAt")
    @Mapping(target = "version", source = "entity.version")
    SysFileTemplateVO toVO(SysFileTemplate entity, SysFile file, ExportTemplateConfig exportConfig,
                           ImportTemplateConfig importConfig, DatasetTemplateConfig datasetConfig,
                           ImportPurpose importPurpose);

    /**
     * 导入用途的显示名称
     *
     * @param purpose 导入用途，可为空
     * @return {@link String} 当前语言的名称，没有用途时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    default String purposeName(ImportPurpose purpose) {
        return Optional.ofNullable(purpose).map(ImportPurpose::nameKey).map(this::translate).orElse(null);
    }

    /**
     * 导入用途的适用范围
     *
     * @param purpose 导入用途，可为空
     * @return {@link ImportScope} 范围，没有用途时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    default ImportScope importScope(ImportPurpose purpose) {
        return Optional.ofNullable(purpose).map(ImportPurpose::scope).orElse(null);
    }

    /**
     * 导入模板允许上传的文件格式列表
     *
     * @param config 导入模板配置，可为空
     * @return {@link List} 允许格式列表，非导入模板为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    default List<FileFormat> allowedFormats(ImportTemplateConfig config) {
        return config == null ? null : config.effectiveAllowedFormats();
    }

    /**
     * 导入模板的表头行号
     *
     * @param config 导入模板配置，可为空
     * @return {@link Integer} 表头行号，非导入模板为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    default Integer headerRow(ImportTemplateConfig config) {
        return config == null ? null : config.effectiveHeaderRow();
    }

    /**
     * 数据模板列配置清单
     *
     * @param config 数据模板配置，可为空
     * @return {@link List} 列配置列表，非数据模板为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    default List<ExportDatasetColumnDTO> datasetColumns(DatasetTemplateConfig config) {
        return config == null ? null : config.columns();
    }

    /**
     * 原文或 i18n 键转当前语言的显示文本，不是词条时原样返回
     *
     * @param text 原文或 i18n 键，可为空
     * @return {@link String} 显示文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @Named("translate")
    default String translate(String text) {
        return text == null ? null : I18nUtils.getMessageOrDefault(text, text);
    }

    /**
     * 按指定语言翻译消息键，找不到对应译文时保留原文
     *
     * @param text   原文或 i18n 键，可为空
     * @param locale 目标语言
     * @return {@link String} 显示文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    default String translate(String text, Locale locale) {
        return text == null ? null : I18nUtils.getMessageOrDefault(text, text, locale);
    }
}
