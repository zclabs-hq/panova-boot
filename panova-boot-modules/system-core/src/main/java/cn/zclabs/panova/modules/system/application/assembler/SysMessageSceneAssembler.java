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

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreAuditFields;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreDeletedField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.MessageReceiverContextDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageReceiverPreviewDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageReceiverRuleDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.*;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageChannel;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageScene;
import cn.zclabs.panova.modules.system.domain.model.MessageExternalReceiver;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneChannelState;
import cn.zclabs.panova.modules.system.domain.model.MessageTemplateIssue;
import cn.zclabs.panova.modules.system.domain.model.ReceiverRuleBasis;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageSceneChannel;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageSceneDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 消息场景配置和渠道账号的对象转换
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysMessageSceneAssembler {

    /**
     * 场景配置数据对象转实体
     *
     * @param dataObject 数据对象
     * @return {@link SysMessageScene} 实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    SysMessageScene toEntity(SysMessageSceneDO dataObject);

    /**
     * 场景配置实体转数据对象
     *
     * @param entity 实体
     * @return {@link SysMessageSceneDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @IgnoreAuditFields
    @IgnoreDeletedField
    SysMessageSceneDO toDO(SysMessageScene entity);

    /**
     * 渠道账号转场景可绑定的选项
     *
     * @param account 渠道账号
     * @return {@link SysMessageChannelOptionVO} 选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Mapping(target = "defaultFlag", expression = "java(account.defaultAccount())")
    @Mapping(target = "enabled", expression = "java(account.enabled())")
    SysMessageChannelOptionVO toChannelOptionVO(SysMessageChannel account);

    /**
     * 已开启渠道的状态转视图
     *
     * @param state 渠道状态
     * @return {@link SysMessageSceneChannelVO} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    SysMessageSceneChannelVO toChannelVO(MessageSceneChannelState state);

    /**
     * 相关人、外部联系人或扩展接收人转可选项，名称按当前语言显示
     *
     * @param code    编码
     * @param nameKey 名称的 i18n 键
     * @return {@link SysMessageSceneOptionVO} 可选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Mapping(target = "name", source = "nameKey", qualifiedByName = "translate")
    SysMessageSceneOptionVO toOptionVO(String code, String nameKey);

    /**
     * 接收人规则转视图，外部地址只返回脱敏值
     *
     * @param rule       规则
     * @param invalidIds 已失效的引用
     * @return {@link SysMessageReceiverRuleVO} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    SysMessageReceiverRuleVO toRuleVO(MessageReceiverRule rule, List<Long> invalidIds);

    /**
     * 不兼容的模板转视图
     *
     * @param issue 模板问题
     * @return {@link SysMessageSceneTemplateIssueVO} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    SysMessageSceneTemplateIssueVO toTemplateIssueVO(MessageTemplateIssue issue);

    /**
     * 页面提交的接收人规则转领域规则，固定外部地址由服务层加密后传入
     *
     * @param dto       页面提交的规则
     * @param addresses 加密后的固定外部地址，非固定外部地址类型为空
     * @return {@link MessageReceiverRule} 规则，尚未调用 {@link MessageReceiverRule#normalized()}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Mapping(target = "addresses", source = "addresses")
    MessageReceiverRule toRule(SysMessageReceiverRuleDTO dto, List<MessageReceiverRule.ExternalAddress> addresses);

    /**
     * 外部地址转视图，只保留 ID 和脱敏值
     *
     * @param address 外部地址
     * @return {@link SysMessageReceiverRuleVO.ExternalAddress} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    SysMessageReceiverRuleVO.ExternalAddress toAddressVO(MessageReceiverRule.ExternalAddress address);

    /**
     * 预览算出的外部接收人转视图，地址只返回脱敏值
     *
     * @param external 外部接收人
     * @return {@link SysMessageReceiverExternalVO} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Mapping(target = "channel", source = "address.channel")
    @Mapping(target = "mask", expression = "java(external.address().mask())")
    SysMessageReceiverExternalVO toExternalVO(MessageExternalReceiver external);

    /**
     * 按当前语言翻译 i18n 键
     *
     * @param key i18n 键
     * @return {@link String} 文案
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Named("translate")
    default String translate(String key) {
        return I18nUtils.getMessage(key);
    }

    /**
     * 渠道 JSON 转列表
     *
     * @param json JSON 数组
     * @return {@link List} 渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    default List<MessageSceneChannel> channelsFromJson(String json) {
        return JsonUtils.fromJsonList(json, MessageSceneChannel.class);
    }

    /**
     * 渠道列表转 JSON
     *
     * @param channels 渠道
     * @return {@link String} JSON 数组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    default String channelsToJson(List<MessageSceneChannel> channels) {
        return JsonUtils.toJson(Objects.requireNonNullElse(channels, List.of()));
    }

    /**
     * 规则 JSON 转列表
     *
     * @param json JSON 数组
     * @return {@link List} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    default List<MessageReceiverRule> rulesFromJson(String json) {
        return JsonUtils.fromJsonList(json, MessageReceiverRule.class);
    }

    /**
     * 规则列表转 JSON，固定外部地址只含密文和脱敏值
     *
     * @param rules 规则
     * @return {@link String} JSON 数组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    default String rulesToJson(List<MessageReceiverRule> rules) {
        return JsonUtils.toJson(Objects.requireNonNullElse(rules, List.of()));
    }

    /**
     * 关联模板 JSON 转列表，未设置时保持为空
     *
     * @param json JSON 数组，可为空
     * @return {@link List} 模板编码；未设置时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    default List<String> templateCodesFromJson(String json) {
        return json == null ? null : JsonUtils.fromJsonList(json, String.class);
    }

    /**
     * 关联模板列表转 JSON，未设置时保持为空
     *
     * @param templateCodes 模板编码，可为空
     * @return {@link String} JSON 数组；未设置时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    default String templateCodesToJson(List<String> templateCodes) {
        return JsonUtils.toJson(templateCodes);
    }

    /**
     * 接收人预览的上下文，相关人、操作人和组织基准取自模拟参数
     *
     * @param previewDTO 模拟参数
     * @param sceneCode  场景编码
     * @param tenantId   场景配置所属租户，平台为空
     * @return {@link MessageReceiverContextDTO} 接收人上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    MessageReceiverContextDTO toReceiverContext(SysMessageReceiverPreviewDTO previewDTO, String sceneCode, Long tenantId);

    /**
     * 消息接收人上下文转规则计算的基准，工作区和单据组织部门取自上下文
     *
     * @param context 接收人上下文
     * @param persons 人员基准，由服务层合并相关人和操作人后传入
     * @return {@link ReceiverRuleBasis} 规则计算的基准
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    ReceiverRuleBasis toBasis(MessageReceiverContextDTO context, Map<String, List<Long>> persons);

    /**
     * 其他模块的规则查询转规则计算的基准，人员基准和单据组织部门取自查询
     *
     * @param query    规则查询
     * @param tenantId 当前工作区租户 ID，平台为空
     * @return {@link ReceiverRuleBasis} 规则计算的基准
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    ReceiverRuleBasis toBasis(ReceiverRuleQueryDTO query, Long tenantId);
}
