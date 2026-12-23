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

package cn.zclabs.panova.modules.system.api.message.scene.spi;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.enums.MessagePriority;
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleDTO;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 模块通过 {@link MessageSceneProvider} 登记的消息场景定义
 * 声明在启动时校验，平台和租户的运行配置另存数据库
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Getter
@Accessors(fluent = true)
public final class MessageSceneDefinition {

    /**
     * 场景编码，例如 {@code sales.order.approved}
     */
    private final String code;

    /**
     * 场景名称的 i18n 键
     */
    private final String nameKey;

    /**
     * 分类
     */
    private final MessageCategory category;

    /**
     * 默认优先级
     */
    private final MessagePriority priority;

    /**
     * 变量声明，按声明顺序
     */
    private final List<Variable> variables;

    /**
     * 业务相关人，例如制单人、审核人，作为接收人规则的人员基准；不含系统自动提供的操作人
     */
    private final List<RelatedUser> relatedUsers;

    /**
     * 本场景提供的外部联系人
     */
    private final List<Contact> contacts;

    /**
     * 业务发送时是否传入单据所属组织，传入后角色、岗位规则可以限定在该组织内
     */
    private final boolean providesAnchorOrg;

    /**
     * 业务发送时是否传入单据所属部门，传入后角色、岗位规则可以限定在该部门内
     */
    private final boolean providesAnchorDept;

    /**
     * 站内信点击后的跳转动作，没有跳转时为空
     */
    private final Action action;

    /**
     * 默认渠道，平台没有保存配置时开启；邮件和短信要等平台绑定账号后才开启，默认模板必须覆盖全部默认渠道
     */
    private final List<MessageChannel> defaultChannels;

    /**
     * 默认接收人规则，工作区没有覆盖时使用
     */
    private final List<ReceiverRuleDTO> defaultRules;

    /**
     * 是否必须送达，为是时不受接收偏好影响
     */
    private final boolean mustDeliver;

    /**
     * 接收人是否由发送方逐次指定，例如手动发送、公告提醒和验证码；为是时场景配置不保存接收人规则
     */
    private final boolean explicitReceivers;

    /**
     * 预置模板的编码：场景配置没有指定默认模板时使用平台上这一编码的模板；默认为场景编码，
     * 按代码批量生成的同类场景可以共用一份模板；模板由迁移脚本写入，启动时找不到则中止启动
     */
    private final String defaultTemplate;

    /**
     * 额外的预置模板编码，一份模板容纳不下各类通知时声明，由发送方按编码指定，不作默认模板；
     * 与预置模板一样由迁移脚本写入平台，启动时检查
     */
    private final List<String> extraPresetTemplates;

    /**
     * 由构建器创建
     *
     * @param builder 构建器
     */
    private MessageSceneDefinition(Builder builder) {
        this.code = builder.code;
        this.nameKey = builder.nameKey;
        this.category = builder.category;
        this.priority = builder.priority;
        this.variables = List.copyOf(builder.variables);
        this.relatedUsers = List.copyOf(builder.relatedUsers);
        this.contacts = List.copyOf(builder.contacts);
        this.providesAnchorOrg = builder.providesAnchorOrg;
        this.providesAnchorDept = builder.providesAnchorDept;
        this.action = builder.action;
        this.defaultChannels = List.copyOf(builder.defaultChannels);
        this.defaultRules = List.copyOf(builder.defaultRules);
        this.mustDeliver = builder.mustDeliver;
        this.explicitReceivers = builder.explicitReceivers;
        this.defaultTemplate = builder.defaultTemplate;
        this.extraPresetTemplates = List.copyOf(builder.extraPresetTemplates);
    }

    /**
     * 开始声明一个场景
     *
     * @param code 场景编码，小写字母开头，以点分隔模块和事件，例如 {@code sales.order.approved}
     * @return {@link Builder} 构建器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static Builder builder(String code) {
        return new Builder(code);
    }

    /**
     * 场景的全部预置模板：预置模板在前，其后是额外的预置模板
     *
     * @return {@link List} 模板编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public List<String> presetTemplates() {
        List<String> codes = new ArrayList<>(extraPresetTemplates.size() + 1);
        codes.add(defaultTemplate);
        codes.addAll(extraPresetTemplates);
        return List.copyOf(codes);
    }

    /**
     * 编码是否为场景的预置模板，含额外的预置模板
     *
     * @param code 模板编码
     * @return {@code boolean} 是预置模板时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean isPresetTemplate(String code) {
        return defaultTemplate.equals(code) || extraPresetTemplates.contains(code);
    }

    /**
     * 表格类型变量的名称；这类变量在正文中整块渲染为表格，清洗 HTML 和测试发送时要单独处理
     *
     * @return {@link Set} 变量名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public Set<String> tableVariables() {
        return variables.stream().filter(variable -> variable.type() == MessageVariableType.TABLE)
            .map(Variable::name).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * 变量声明；模板页面上的显示名称依次读取 i18n 键 {@code 场景名称键.variable.变量名}、{@code message.variable.common.变量名}，都没有配置时显示变量名
     *
     * @param name          变量名，模板中写作 {@code {{name}}}
     * @param type          变量类型
     * @param maxLength     STRING 的最大长度，其他类型为空
     * @param sample        示例值，用于预览
     * @param enumKeyPrefix ENUM 名称的 i18n 键前缀，其他类型为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @lombok.Builder
    public record Variable(String name, MessageVariableType type, Integer maxLength,
                           String sample, String enumKeyPrefix) {
    }

    /**
     * 业务相关人声明，例如制单人、审核人
     *
     * @param code    相关人编码，业务发送时用同一编码传入用户 ID，接收人规则用它作人员基准
     * @param nameKey 显示名称的 i18n 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public record RelatedUser(String code, String nameKey) {
    }

    /**
     * 外部联系人声明，例如客户联系人
     *
     * @param code    联系人编码，业务发送时用同一编码传入姓名和地址
     * @param nameKey 显示名称的 i18n 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public record Contact(String code, String nameKey) {
    }

    /**
     * 站内信点击后的跳转动作，链接不写在模板中
     *
     * @param route  前端路由名称
     * @param params 路由参数名，业务发送时传入取值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public record Action(String route, List<String> params) {

        /**
         * 参数名复制为不可变列表
         *
         * @param route  前端路由名称
         * @param params 路由参数名
         */
        public Action {
            params = CollectionUtils.copyList(params);
        }
    }

    /**
     * 场景定义构建器，由 {@link MessageSceneDefinition#builder(String)} 创建
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Builder {

        /**
         * 场景编码
         */
        private final String code;

        /**
         * 场景名称的 i18n 键
         */
        private String nameKey;

        /**
         * 分类
         */
        private MessageCategory category;

        /**
         * 默认优先级
         */
        private MessagePriority priority = MessagePriority.NORMAL;

        /**
         * 变量声明
         */
        private final List<Variable> variables = new ArrayList<>();

        /**
         * 业务相关人声明
         */
        private final List<RelatedUser> relatedUsers = new ArrayList<>();

        /**
         * 外部联系人声明
         */
        private final List<Contact> contacts = new ArrayList<>();

        /**
         * 是否传入单据所属组织
         */
        private boolean providesAnchorOrg;

        /**
         * 是否传入单据所属部门
         */
        private boolean providesAnchorDept;

        /**
         * 跳转动作
         */
        private Action action;

        /**
         * 默认渠道
         */
        private final List<MessageChannel> defaultChannels = new ArrayList<>();

        /**
         * 默认接收人规则
         */
        private final List<ReceiverRuleDTO> defaultRules = new ArrayList<>();

        /**
         * 是否必须送达
         */
        private boolean mustDeliver;

        /**
         * 接收人是否由发送方指定
         */
        private boolean explicitReceivers;

        /**
         * 预置模板的编码
         */
        private String defaultTemplate;

        /**
         * 额外的预置模板编码
         */
        private final List<String> extraPresetTemplates = new ArrayList<>();

        /**
         * 场景名称的 i18n 键，默认为 {@code message.scene.<场景编码>}，只有不按这个约定命名时才需要设置
         *
         * @param nameKey 场景名称的 i18n 键
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder nameKey(String nameKey) {
            this.nameKey = nameKey;
            return this;
        }

        /**
         * @param category 分类
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder category(MessageCategory category) {
            this.category = category;
            return this;
        }

        /**
         * @param priority 默认优先级，未声明时为 NORMAL
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder priority(MessagePriority priority) {
            this.priority = priority;
            return this;
        }

        /**
         * 声明带最大长度的变量，用于 STRING
         *
         * @param name      变量名
         * @param type      变量类型
         * @param maxLength 最大长度
         * @param sample    示例值
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder variable(String name, MessageVariableType type, int maxLength, String sample) {
            variables.add(Variable.builder()
                .name(name)
                .type(type)
                .maxLength(maxLength)
                .sample(sample)
                .build());
            return this;
        }

        /**
         * 声明不限长度的变量，用于数值、金额、日期等类型
         *
         * @param name   变量名
         * @param type   变量类型
         * @param sample 示例值
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder variable(String name, MessageVariableType type, String sample) {
            variables.add(Variable.builder()
                .name(name)
                .type(type)
                .sample(sample)
                .build());
            return this;
        }


        /**
         * 声明枚举变量，按语言输出 {@code keyPrefix + 枚举值} 对应的名称
         *
         * @param name      变量名
         * @param keyPrefix i18n 键前缀
         * @param sample    示例值
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder enumVariable(String name, String keyPrefix, String sample) {
            variables.add(Variable.builder()
                .name(name)
                .type(MessageVariableType.ENUM)
                .sample(sample)
                .enumKeyPrefix(keyPrefix)
                .build());
            return this;
        }

        /**
         * 声明业务相关人
         *
         * @param relatedCode 相关人编码
         * @param relatedName 显示名称的 i18n 键
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder relatedUser(String relatedCode, String relatedName) {
            relatedUsers.add(new RelatedUser(relatedCode, relatedName));
            return this;
        }

        /**
         * 声明外部联系人
         *
         * @param contactCode 联系人编码
         * @param contactName 显示名称的 i18n 键
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder contact(String contactCode, String contactName) {
            contacts.add(new Contact(contactCode, contactName));
            return this;
        }

        /**
         * 声明业务发送时传入单据所属组织
         *
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder providesAnchorOrg() {
            this.providesAnchorOrg = true;
            return this;
        }

        /**
         * 声明业务发送时传入单据所属部门
         *
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder providesAnchorDept() {
            this.providesAnchorDept = true;
            return this;
        }

        /**
         * 声明业务发送时同时传入单据所属组织和部门
         *
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder providesAnchorOrgAndDept() {
            return providesAnchorOrg().providesAnchorDept();
        }

        /**
         * 声明站内信跳转动作
         *
         * @param route  前端路由名称
         * @param params 路由参数名
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder action(String route, String... params) {
            this.action = new Action(route, Arrays.asList(params));
            return this;
        }

        /**
         * 声明默认渠道
         *
         * @param channels 渠道
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder defaultChannels(MessageChannel... channels) {
            defaultChannels.addAll(Arrays.asList(channels));
            return this;
        }

        /**
         * 追加一条默认接收人规则
         *
         * @param rule 规则，只能使用不带 ID 的类型
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder defaultRule(ReceiverRuleDTO rule) {
            defaultRules.add(rule);
            return this;
        }

        /**
         * 声明必须送达，不受接收偏好影响
         *
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder mustDeliver() {
            this.mustDeliver = true;
            return this;
        }

        /**
         * 声明接收人由发送方逐次指定，例如手动发送的本次范围、公告的发布范围；场景配置不保存接收人规则
         *
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder explicitReceivers() {
            this.explicitReceivers = true;
            return this;
        }

        /**
         * 指定预置模板的编码，默认为场景编码；按代码批量生成的同类场景共用一份模板时设置
         *
         * @param code 平台模板的编码，由迁移脚本写入
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder defaultTemplate(String code) {
            this.defaultTemplate = code;
            return this;
        }

        /**
         * 声明额外的预置模板，供发送方按编码指定；一份预置模板容纳不下各类通知的内容时设置
         *
         * @param codes 平台模板的编码，由迁移脚本写入
         * @return {@link Builder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public Builder extraPresetTemplates(String... codes) {
            this.extraPresetTemplates.addAll(List.of(codes));
            return this;
        }

        /**
         * 完成声明；只检查必填项，其余约束在启动时由场景注册表统一校验
         *
         * @return {@link MessageSceneDefinition} 场景定义
         * @throws IllegalStateException 编码或分类缺失时
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-11
         */
        public MessageSceneDefinition build() {
            if (code == null || category == null) {
                throw new IllegalStateException("消息场景缺少编码或分类: %s".formatted(code));
            }
            if (nameKey == null) {
                nameKey = "message.scene.%s".formatted(code);
            }
            if (defaultTemplate == null) {
                defaultTemplate = code;
            }
            Objects.requireNonNull(priority, "priority");
            return new MessageSceneDefinition(this);
        }
    }
}
