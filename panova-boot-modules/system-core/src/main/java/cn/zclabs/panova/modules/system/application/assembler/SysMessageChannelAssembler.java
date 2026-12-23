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
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.*;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageChannelCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageChannelUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageChannelDriverVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageChannelVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageChannel;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageChannelDO;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageChannelFieldDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;
import java.util.Map;

/**
 * 渠道账号对象转换；VO 只包含非密钥配置和密钥键名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
@Mapper(config = MapStructConfiguration.class, imports = {FlagUtils.class, CommonStatus.class})
public interface SysMessageChannelAssembler
    extends Assembler<SysMessageChannel, SysMessageChannelVO, SysMessageChannelDO>,
    Assembler.Command<SysMessageChannel, SysMessageChannelCreateDTO, SysMessageChannelUpdateDTO> {

    /**
     * 新建请求转为启用、非默认的实体；渠道类型取自驱动，配置项须按驱动拆分并加密，由用例填入
     *
     * @param dto 新建请求
     * @return {@link SysMessageChannel} 渠道账号实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Override
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Mapping(target = "channelType", ignore = true)
    @Mapping(target = "config", ignore = true)
    @Mapping(target = "secretConfig", ignore = true)
    @Mapping(target = "isDefault", expression = "java(FlagUtils.toValue(false))")
    @Mapping(target = "status", expression = "java(CommonStatus.ENABLED.getCode())")
    SysMessageChannel toCreateEntity(SysMessageChannelCreateDTO dto);

    /**
     * 修改请求转为实体；编码、驱动和渠道类型不可修改，配置项由用例合并原密钥后填入
     *
     * @param dto 修改请求
     * @return {@link SysMessageChannel} 只含可修改字段的渠道账号实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Override
    @IgnoreAuditFields
    @Mapping(target = "code", ignore = true)
    @Mapping(target = "channelType", ignore = true)
    @Mapping(target = "provider", ignore = true)
    @Mapping(target = "config", ignore = true)
    @Mapping(target = "secretConfig", ignore = true)
    @Mapping(target = "isDefault", ignore = true)
    @Mapping(target = "status", ignore = true)
    SysMessageChannel toUpdateEntity(SysMessageChannelUpdateDTO dto);

    /**
     * 持久化对象转为 VO，驱动可用状态由用例补充
     *
     * @param dataObject 持久化对象
     * @return {@link SysMessageChannelVO} 不含密钥值的账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Override
    @Mapping(target = "config", source = "config", qualifiedByName = "configValues")
    @Mapping(target = "secretKeys", source = "secretConfig", qualifiedByName = "secretKeys")
    @Mapping(target = "providerAvailable", ignore = true)
    SysMessageChannelVO toVO(SysMessageChannelDO dataObject);

    /**
     * 实体转为持久化对象，审计字段由框架填充；账号只属于平台，租户字段保持为空
     *
     * @param entity 实体
     * @return {@link SysMessageChannelDO} 持久化对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysMessageChannelDO toDO(SysMessageChannel entity);

    /**
     * 解析非密钥配置
     *
     * @param json 配置 JSON
     * @return {@link Map} 配置键值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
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
     * @since 1.0.0 - 2026-04-05
     */
    @Named("secretKeys")
    default List<String> secretKeys(String json) {
        return List.copyOf(JsonUtils.toStringMap(json).keySet());
    }

    /**
     * 驱动转视图，配置项按驱动声明的顺序
     *
     * @param provider    提供方
     * @param channelType 渠道类型
     * @param fields      配置项
     * @return {@link SysMessageChannelDriverVO} 驱动
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    SysMessageChannelDriverVO toDriverVO(String provider, MessageChannel channelType,
                                         List<MessageChannelFieldDTO> fields);

    /**
     * 驱动配置项转视图
     *
     * @param field 配置项
     * @return {@link SysMessageChannelDriverVO.Field} 配置项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    SysMessageChannelDriverVO.Field toDriverFieldVO(MessageChannelFieldDTO field);
}
