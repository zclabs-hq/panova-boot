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
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 消息模板；在场景配置页新建时，草稿取场景当前默认模板的内容
 *
 * @param id              模板 ID，草稿为空
 * @param code            模板编码，草稿为空
 * @param name            模板名称，预置模板已翻译
 * @param remark          备注
 * @param preset          是否为场景的预置模板；预置模板由迁移脚本写入平台，不能删除
 * @param readonly        是否只读；租户查看平台模板时为 true
 * @param scenes          当前工作区使用它的场景：关联它的场景，以及以它为预置模板的场景
 * @param channels        关联场景开启且可用的渠道，这些渠道须有完整内容
 * @param locales         已选语言
 * @param defaultLocale   默认语言
 * @param smsChannelCode  短信配置所属的渠道账号
 * @param sceneSmsChannel 关联场景使用的短信账号，都未开启短信时为空
 * @param contents        各渠道、各语言的内容；列表中不返回
 * @param variables       可插入的变量：关联场景共同声明的变量在前，内置变量在后；列表中不返回
 * @param updatedAt       最后修改时间，草稿为空
 * @param version         版本号，草稿为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "消息模板")
public record SysMessageTemplateVO(
    @Schema(title = "模板 ID", description = "草稿为空。") Long id,
    @Schema(title = "模板编码", description = "草稿为空。", example = "sales.order.approved") String code,
    @Schema(title = "模板名称") String name,
    @Schema(title = "备注") String remark,
    @Schema(title = "是否预置模板", description = "场景定义引用的平台模板，由迁移脚本写入，不能删除。") boolean preset,
    @Schema(title = "是否只读", description = "租户查看平台模板时为 true。") boolean readonly,
    @Schema(title = "使用它的场景", description = "关联它的场景，以及以它为预置模板的场景。") List<Scene> scenes,
    @Schema(title = "关联场景开启的渠道") List<MessageChannel> channels,
    @Schema(title = "已选语言") List<String> locales,
    @Schema(title = "默认语言") String defaultLocale,
    @Schema(title = "短信账号编码") String smsChannelCode,
    @Schema(title = "场景使用的短信账号") String sceneSmsChannel,
    @Schema(title = "内容", description = "渠道 → 语言 → 内容；列表中不返回。")
    Map<MessageChannel, Map<String, Content>> contents,
    @Schema(title = "可插入的变量", description = "列表中不返回。") List<Variable> variables,
    @Schema(title = "最后修改时间") Instant updatedAt,
    @Schema(title = "版本号") Integer version) implements Serializable {

    @Serial
    private static final long serialVersionUID = 6620394154021765338L;

    /**
     * 模板中一个渠道、一种语言的内容
     *
     * @param title                标题；邮件为主题
     * @param body                 正文；邮件为清洗后的 HTML
     * @param editorDocument       邮件正文的 Tiptap 文档
     * @param preview              短信预览文案
     * @param providerTemplateCode 短信服务商模板编号
     * @param signName             短信签名
     * @param paramMapping         短信服务商参数名到场景变量名的对应关系
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @Schema(name = "SysMessageTemplateVO.Content", title = "模板内容")
    public record Content(
        @Schema(title = "标题") String title,
        @Schema(title = "正文") String body,
        @Schema(title = "编辑器文档") Map<String, Object> editorDocument,
        @Schema(title = "短信预览文案") String preview,
        @Schema(title = "服务商模板编号") String providerTemplateCode,
        @Schema(title = "短信签名") String signName,
        @Schema(title = "参数映射") Map<String, String> paramMapping)
        implements Serializable {

        @Serial
        private static final long serialVersionUID = -1726309548812640953L;

    }

    /**
     * 关联了模板的场景
     *
     * @param sceneCode       场景编码
     * @param sceneName       场景名称，取当前工作区的显示名称
     * @param category        分类
     * @param channels        场景开启且账号可用的渠道，测试发送只能选这些渠道
     * @param defaultTemplate 是否为该场景的默认模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @Schema(name = "SysMessageTemplateVO.Scene", title = "关联了模板的场景")
    public record Scene(
        @Schema(title = "场景编码", example = "sales.order.approved") String sceneCode,
        @Schema(title = "场景名称") String sceneName,
        @Schema(title = "分类") MessageCategory category,
        @Schema(title = "开启的渠道") List<MessageChannel> channels,
        @Schema(title = "是否默认模板") boolean defaultTemplate) implements Serializable {

        @Serial
        private static final long serialVersionUID = -1839460275531902418L;
    }

    /**
     * 模板可以插入的变量
     *
     * @param name      变量名，模板中写作 {@code {{name}}}
     * @param type      类型
     * @param label     显示名称；场景变量没有配置名称时为变量名
     * @param sample    示例值
     * @param maxLength 文本最大长度
     * @param builtIn   是否系统内置变量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @Schema(name = "SysMessageTemplateVO.Variable", title = "模板变量")
    public record Variable(
        @Schema(title = "变量名", example = "orderNo") String name,
        @Schema(title = "类型") MessageVariableType type,
        @Schema(title = "显示名称") String label,
        @Schema(title = "示例值") String sample,
        @Schema(title = "最大长度") Integer maxLength,
        @Schema(title = "是否内置变量") boolean builtIn)
        implements Serializable {

        @Serial
        private static final long serialVersionUID = 2961743058812275106L;

    }
}
