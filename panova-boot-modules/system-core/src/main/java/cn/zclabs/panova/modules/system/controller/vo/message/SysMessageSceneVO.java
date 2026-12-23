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

package cn.zclabs.panova.modules.system.controller.vo.message;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.enums.MessagePriority;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 消息场景及当前工作区的配置
 *
 * @param sceneCode           场景编码
 * @param name                显示名称
 * @param defaultName         代码中的默认名称，已按当前语言翻译
 * @param category            分类
 * @param priority            默认优先级
 * @param status              当前工作区保存的状态，0 停用，1 启用
 * @param effectiveStatus     实际生效的状态；平台停用时租户也视为停用
 * @param customized          当前工作区是否保存过配置；为 false 时显示系统默认
 * @param canDisable          能否停用；SECURITY 分类不能停用
 * @param explicitReceivers   接收人是否由发送方逐次指定；为 true 时不配置接收人规则
 * @param availableChannels   当前工作区可选择的渠道
 * @param channels            已开启的渠道
 * @param receiverRules       接收人规则
 * @param relatedUsers        可用的业务相关人，含操作人
 * @param contacts            可用的外部联系人
 * @param providers           可用的扩展接收人
 * @param providesAnchorOrg   业务发送时是否传入单据所属组织
 * @param providesAnchorDept  业务发送时是否传入单据所属部门
 * @param usesTemplates       是否使用模板；手动发送每次填写正文，为 false
 * @param templateInherited   模板关联是否沿用平台；平台工作区始终为 false
 * @param presetTemplateCode  场景定义引用的预置模板编码，始终可用；手动发送为空
 * @param templateCodes       实际生效的关联模板编码，沿用平台时为平台的关联；不含预置模板
 * @param defaultTemplateCode 实际生效的默认模板编码，为空表示使用预置模板
 * @param templateIssues      可用模板中不满足当前场景要求的模板；列表页不检查，为空
 * @param remark              备注
 * @param id                  配置行主键，未保存过时为空
 * @param version             版本号，未保存过时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Builder
@Schema(title = "消息场景及当前工作区的配置")
public record SysMessageSceneVO(
    @Schema(title = "场景编码", example = "sales.order.approved") String sceneCode,
    @Schema(title = "显示名称") String name,
    @Schema(title = "默认名称") String defaultName,
    @Schema(title = "分类") MessageCategory category,
    @Schema(title = "默认优先级") MessagePriority priority,
    @Schema(title = "状态") Integer status,
    @Schema(title = "实际生效的状态") Integer effectiveStatus,
    @Schema(title = "是否已修改") boolean customized,
    @Schema(title = "能否停用") boolean canDisable,
    @Schema(title = "是否由发送方指定接收人") boolean explicitReceivers,
    @Schema(title = "可选择的渠道") List<MessageChannel> availableChannels,
    @Schema(title = "已开启的渠道") List<SysMessageSceneChannelVO> channels,
    @Schema(title = "接收人规则") List<SysMessageReceiverRuleVO> receiverRules,
    @Schema(title = "业务相关人") List<SysMessageSceneOptionVO> relatedUsers,
    @Schema(title = "外部联系人") List<SysMessageSceneOptionVO> contacts,
    @Schema(title = "扩展接收人") List<SysMessageSceneOptionVO> providers,
    @Schema(title = "是否传入单据所属组织") boolean providesAnchorOrg,
    @Schema(title = "是否传入单据所属部门") boolean providesAnchorDept,
    @Schema(title = "是否使用模板", description = "手动发送每次填写正文，为 false。") boolean usesTemplates,
    @Schema(title = "模板关联是否沿用平台") boolean templateInherited,
    @Schema(title = "预置模板编码", description = "场景定义引用的平台模板，始终可用；手动发送为空。") String presetTemplateCode,
    @Schema(title = "关联的模板编码") List<String> templateCodes,
    @Schema(title = "默认模板编码", description = "为空表示使用预置模板。") String defaultTemplateCode,
    @Schema(title = "不兼容的模板", description = "列表页不检查，为空。") List<SysMessageSceneTemplateIssueVO> templateIssues,
    @Schema(title = "备注") String remark,
    @Schema(title = "配置行主键", description = "未保存过时为空。") Long id,
    @Schema(title = "版本号") Integer version) implements Serializable {

    @Serial
    private static final long serialVersionUID = 3326509841177625093L;
}
