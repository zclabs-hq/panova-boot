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
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.*;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileStorageDriverVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileStorageOptionVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileStorageVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFileStorage;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysFileStorageDO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileStorageFieldDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;
import java.util.Map;

/**
 * 存储配置对象转换；VO 只包含非密钥配置和密钥键名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-02
 */
@Mapper(config = MapStructConfiguration.class, imports = {FlagUtils.class, CommonStatus.class})
public interface SysFileStorageAssembler extends Assembler<SysFileStorage, SysFileStorageVO, SysFileStorageDO>,
    Assembler.Command<SysFileStorage, SysFileStorageCreateDTO, SysFileStorageUpdateDTO> {

    /**
     * 新建请求转为启用、非默认的实体；配置项须按驱动拆分并加密，由用例填入
     *
     * @param dto 新建请求
     * @return {@link SysFileStorage} 存储配置实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Mapping(target = "config", ignore = true)
    @Mapping(target = "secretConfig", ignore = true)
    @Mapping(target = "isDefault", expression = "java(FlagUtils.toValue(false))")
    @Mapping(target = "status", expression = "java(CommonStatus.ENABLED.getCode())")
    SysFileStorage toCreateEntity(SysFileStorageCreateDTO dto);

    /**
     * 修改请求转为实体；标识和驱动不可修改，配置项由用例合并原密钥后填入
     *
     * @param dto 修改请求
     * @return {@link SysFileStorage} 只含可修改字段的存储配置实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    @IgnoreAuditFields
    @Mapping(target = "code", ignore = true)
    @Mapping(target = "provider", ignore = true)
    @Mapping(target = "config", ignore = true)
    @Mapping(target = "secretConfig", ignore = true)
    @Mapping(target = "isDefault", ignore = true)
    @Mapping(target = "status", ignore = true)
    SysFileStorage toUpdateEntity(SysFileStorageUpdateDTO dto);

    /**
     * 持久化对象转为 VO，驱动可用状态由用例补充
     *
     * @param dataObject 持久化对象
     * @return {@link SysFileStorageVO} 不含密钥值的配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    @Mapping(target = "config", source = "config", qualifiedByName = "configValues")
    @Mapping(target = "secretKeys", source = "secretConfig", qualifiedByName = "secretKeys")
    @Mapping(target = "providerAvailable", ignore = true)
    SysFileStorageVO toVO(SysFileStorageDO dataObject);

    /**
     * 实体转为持久化对象，审计字段由框架填充
     *
     * @param entity 实体
     * @return {@link SysFileStorageDO} 持久化对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysFileStorageDO toDO(SysFileStorage entity);

    /**
     * 解析非密钥配置
     *
     * @param json 配置 JSON
     * @return {@link Map} 配置键值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Named("configValues")
    default Map<String, String> configValues(String json) {
        return JsonUtils.toStringMap(json);
    }

    /**
     * 只取已填写的密钥键名，不解密
     *
     * @param json 密钥配置 JSON
     * @return {@link List} 密钥键名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Named("secretKeys")
    default List<String> secretKeys(String json) {
        return List.copyOf(JsonUtils.toStringMap(json).keySet());
    }

    /**
     * 驱动转视图，配置项按驱动声明的顺序
     *
     * @param provider 驱动标识
     * @param fields   配置项
     * @return {@link SysFileStorageDriverVO} 驱动
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    SysFileStorageDriverVO toDriverVO(String provider, List<FileStorageFieldDTO> fields);

    /**
     * 驱动配置项转视图
     *
     * @param field 配置项
     * @return {@link SysFileStorageDriverVO.Field} 配置项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    SysFileStorageDriverVO.Field toDriverFieldVO(FileStorageFieldDTO field);

    /**
     * 存储配置转选择项
     *
     * @param storage         存储配置，含已停用的
     * @param supportsSharing 是否支持分享链接
     * @param maxShareSeconds 分享链接最长有效秒数，已按上传规则收紧
     * @return {@link SysFileStorageOptionVO} 选择项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    SysFileStorageOptionVO toOptionVO(SysFileStorage storage, boolean supportsSharing, long maxShareSeconds);
}
