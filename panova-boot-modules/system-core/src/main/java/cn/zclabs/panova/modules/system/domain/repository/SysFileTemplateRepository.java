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

package cn.zclabs.panova.modules.system.domain.repository;

import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.FileTemplateType;
import cn.zclabs.panova.modules.system.domain.entity.SysFileTemplate;

import java.util.List;

/**
 * 单据模板仓储；平台模板的租户 ID 为空，所有方法都按传入的工作区显式限定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
public interface SysFileTemplateRepository {

    /**
     * 读取工作区内的一条模板记录
     *
     * @param tenantId 工作区租户，平台为 null
     * @param id       模板 ID
     * @return {@link SysFileTemplate} 模板；不存在或不属于该工作区时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    SysFileTemplate findById(Long tenantId, Long id);

    /**
     * 工作区内的模板记录，含已停用，按业务、模板类型、排序、编码、语言和格式升序
     *
     * @param tenantId       工作区租户，平台为 null
     * @param businessModule 业务模块筛选，可为空
     * @param businessType   业务类型筛选，可为空
     * @param templateType   模板类型筛选，可为空
     * @param locale         语言版本筛选，可为空
     * @return {@link List} 模板记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    List<SysFileTemplate> findByWorkspace(Long tenantId, String businessModule, String businessType,
                                          FileTemplateType templateType, String locale);

    /**
     * 工作区内的模板记录，含已停用，按业务、模板类型、排序、编码、语言和格式升序
     *
     * @param tenantId       工作区租户，平台为 null
     * @param businessModule 业务模块筛选，可为空
     * @param businessType   业务类型筛选，可为空
     * @param templateType   模板类型筛选，可为空
     * @return {@link List} 模板记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    default List<SysFileTemplate> findByWorkspace(Long tenantId, String businessModule, String businessType,
                                                  FileTemplateType templateType) {
        return findByWorkspace(tenantId, businessModule, businessType, templateType, null);
    }

    /**
     * 工作区内编码和语言相同的全部记录，含已停用的记录，单据和数据模板每种格式一条
     *
     * @param tenantId       工作区租户，平台为 null
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param templateType   模板类型
     * @param code           模板编码
     * @param locale         语言版本，为空时不限语言
     * @return {@link List} 匹配编码的记录，按语言和格式升序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    List<SysFileTemplate> findGroup(Long tenantId, String businessModule, String businessType,
                                    FileTemplateType templateType, String code, String locale);

    /**
     * 工作区内同一编码的全部记录（跨语言），含已停用
     *
     * @param tenantId       工作区租户，平台为 null
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param templateType   模板类型
     * @param code           模板编码
     * @return {@link List} 同一编码的记录，按语言和格式升序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    default List<SysFileTemplate> findGroup(Long tenantId, String businessModule, String businessType,
                                            FileTemplateType templateType, String code) {
        return findGroup(tenantId, businessModule, businessType, templateType, code, null);
    }

    /**
     * 本工作区和平台在该业务、该模板类型下的记录，含已停用；租户工作区同时返回两级，平台工作区只返回平台
     *
     * @param tenantId       工作区租户，平台为 null
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param templateType   模板类型
     * @return {@link List} 模板记录，按排序、编码、语言和格式升序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    List<SysFileTemplate> findWithPlatform(Long tenantId, String businessModule, String businessType,
                                           FileTemplateType templateType);

    /**
     * 检查同一工作区、业务和模板类型下是否已使用该编码，包含所有语言和已停用的记录
     *
     * @param tenantId       工作区租户，平台为 null
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param templateType   模板类型
     * @param code           模板编码
     * @return {@code boolean} 已存在时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    boolean existsGroup(Long tenantId, String businessModule, String businessType,
                        FileTemplateType templateType, String code);

    /**
     * 工作区内同一业务、同一模板类型下是否已有该编码、语言和格式的记录
     *
     * @param tenantId       工作区租户，平台为 null
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param templateType   模板类型
     * @param code           模板编码
     * @param locale         语言版本
     * @param fileFormat     格式，导入模板为空
     * @return {@code boolean} 已存在时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    boolean exists(Long tenantId, String businessModule, String businessType, FileTemplateType templateType,
                   String code, String locale, FileFormat fileFormat);

    /**
     * 核对模板记录仍是指定版本，读取原件期间被修改或删除时为 false
     *
     * @param tenantId 模板所在的工作区，平台为 null
     * @param id       模板 ID
     * @param version  已读取的版本号
     * @return {@code boolean} 仍为该版本时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    boolean existsVersion(Long tenantId, Long id, int version);

    /**
     * 新增模板后，将数据库生成的主键和初始版本号写回实体
     *
     * @param template 模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    void save(SysFileTemplate template);

    /**
     * 按版本号更新模板
     *
     * @param template 模板，携带读取时的版本号
     * @return {@code boolean} 版本一致并已更新时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-12
     */
    boolean update(SysFileTemplate template);

    /**
     * 按主键、工作区和预期版本逻辑删除单条模板并递增版本
     *
     * @param tenantId        工作区租户，平台为 null
     * @param id              模板 ID
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code boolean} 删除了恰好一行时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean removeByIdAndVersion(Long tenantId, Long id, Integer expectedVersion);
}
