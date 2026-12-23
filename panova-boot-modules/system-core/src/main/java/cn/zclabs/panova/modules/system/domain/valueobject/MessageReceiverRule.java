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

package cn.zclabs.panova.modules.system.domain.valueobject;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ReceiverRange;
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleCriteriaDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import lombok.Builder;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * 场景接收人规则，外部地址仅保存密文和脱敏值
 * 本类校验结构，服务层校验引用对象的工作区归属
 *
 * @param mode         包含或排除
 * @param type         规则类型
 * @param ids          用户、角色、岗位、部门或组织 ID
 * @param base         人员基准、联系人编码或扩展提供者编码
 * @param range        范围限定，只用于角色和岗位
 * @param rangeBase    范围参照：{@link ReceiverRange#BASE_DOCUMENT} 表示单据，其他值为人员基准编码
 * @param includeChild 部门、组织是否包含下级
 * @param level        向上级数，只用于部门负责人和直属上级
 * @param channel      固定外部地址的渠道
 * @param channels     外部联系人使用的渠道
 * @param addresses    固定外部地址
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Builder
public record MessageReceiverRule(ReceiverRuleMode mode, ReceiverRuleType type, List<Long> ids, String base,
                                  ReceiverRange range, String rangeBase, Boolean includeChild, Integer level,
                                  MessageChannel channel, List<MessageChannel> channels,
                                  List<ExternalAddress> addresses) implements Serializable {

    @Serial
    private static final long serialVersionUID = 7665811634096862497L;

    /**
     * 一个场景最多保存的规则数
     */
    public static final int MAX_RULES = 50;

    /**
     * 一条规则最多引用的 ID 数
     */
    public static final int MAX_IDS = 200;

    /**
     * 一条规则最多填写的外部地址数
     */
    public static final int MAX_ADDRESSES = 20;


    /**
     * 列表复制为不可变列表
     *
     * @param mode         包含或排除
     * @param type         规则类型
     * @param ids          ID 列表
     * @param base         基准编码
     * @param range        范围限定
     * @param rangeBase    范围参照
     * @param includeChild 是否包含下级
     * @param level        向上级数
     * @param channel      固定外部地址的渠道
     * @param channels     外部联系人使用的渠道
     * @param addresses    固定外部地址
     */
    public MessageReceiverRule {
        ids = CollectionUtils.copyList(ids);
        channels = CollectionUtils.copyList(channels);
        addresses = CollectionUtils.copyList(addresses);
    }

    /**
     * 由代码中声明的默认规则转换；默认规则不允许使用固定外部地址，因此不涉及加密
     *
     * @param rule 默认规则
     * @return {@link MessageReceiverRule} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static MessageReceiverRule from(ReceiverRuleDTO rule) {
        return MessageReceiverRule.builder()
            .mode(rule.mode())
            .type(rule.type())
            .base(rule.base())
            .level(rule.level())
            .channels(rule.channels())
            .build()
            .normalized();
    }

    /**
     * 按全员，或按指定的用户、角色、岗位、部门、组织计算接收人的规则；公告发布范围只用这几类
     *
     * @param mode         包含或排除
     * @param type         全员，或用户、角色、岗位、部门、组织
     * @param ids          对象 ID，全员时为空
     * @param includeChild 部门、组织是否包含下级
     * @return {@link MessageReceiverRule} 规则，尚未调用 {@link #normalized()}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static MessageReceiverRule ofIds(ReceiverRuleMode mode, ReceiverRuleType type, List<Long> ids,
                                            Boolean includeChild) {
        return MessageReceiverRule.builder()
            .mode(mode)
            .type(type)
            .ids(ids)
            .includeChild(includeChild)
            .build();
    }

    /**
     * 是否排除规则
     *
     * @return {@code boolean} 排除规则为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean excluded() {
        return mode == ReceiverRuleMode.EXCLUDE;
    }

    /**
     * 是否包含下级，为空时按否处理
     *
     * @return {@code boolean} 包含下级为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean withChildren() {
        return BooleanUtils.isTrue(includeChild);
    }

    /**
     * 转为按内部用户计算的规则，不保留外部地址相关参数
     *
     * @return {@link ReceiverRuleCriteriaDTO} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public ReceiverRuleCriteriaDTO toCriteria() {
        return ReceiverRuleCriteriaDTO.builder()
            .mode(mode)
            .type(type)
            .ids(ids)
            .base(base)
            .range(range)
            .rangeBase(rangeBase)
            .includeChild(includeChild)
            .level(level)
            .build();
    }

    /**
     * 只保留该类型用到的参数，其余置空，避免页面切换类型后残留的值写入库中
     *
     * @return {@link MessageReceiverRule} 清理后的规则；类型为空时原样返回
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public MessageReceiverRule normalized() {
        if (type == null) {
            return this;
        }
        boolean ranged = type.supportsRange() && range != null;
        return MessageReceiverRule.builder()
            .mode(mode)
            .type(type)
            .ids(type.referencesIds() ? distinct(ids) : null)
            .base(type.referencesIds() || type == ReceiverRuleType.EXTERNAL ? null : StringUtils.trimToNull(base))
            .range(ranged ? range : null)
            .rangeBase(ranged ? StringUtils.trimToNull(rangeBase) : null)
            .includeChild(type == ReceiverRuleType.DEPT || type == ReceiverRuleType.ORG ? withChildren() : null)
            .level(type == ReceiverRuleType.DEPT_LEADER || type == ReceiverRuleType.DIRECT_LEADER ? level : null)
            .channel(type == ReceiverRuleType.EXTERNAL ? channel : null)
            .channels(type == ReceiverRuleType.CONTACT ? distinct(channels) : null)
            .addresses(type == ReceiverRuleType.EXTERNAL ? addresses : null)
            .build();
    }

    /**
     * 按场景定义校验规则结构，遇到第一个问题即抛出
     *
     * @param position      规则序号，从 1 开始，用于提示
     * @param definition    场景定义
     * @param providerCodes 适用于本场景的扩展提供者编码
     * @throws BizException 规则不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public void validate(int position, MessageSceneDefinition definition, Collection<String> providerCodes) {
        // 1. 包含或排除方式和规则类型必须有效
        if (mode == null || type == null) {
            throw BizException.i18n("message.rule.type.invalid", position);
        }

        // 2. 校验引用数量及范围参照，用户和组织等引用是否有效由服务层检查
        if (type.referencesIds()) {
            validateIds(position);
        }
        if (type.supportsRange() && range != null) {
            validateRangeBase(position, definition);
        }

        // 3. 按规则类型校验人员基准、向上级数、联系人或外部地址配置
        switch (type) {
            case ALL -> throw BizException.i18n("message.rule.all.not-allowed", position);
            case USER, ROLE, POSITION, DEPT, ORG -> {
                // ID 和范围已在前面校验
            }
            case RELATED -> validatePersonBase(position, definition);
            case DEPT_LEADER, DIRECT_LEADER -> {
                validatePersonBase(position, definition);
                if (level == null || level < 1 || level > ReceiverRuleType.LEVEL_MAX) {
                    throw BizException.i18n("message.rule.level.invalid", position, ReceiverRuleType.LEVEL_MAX);
                }
            }
            case CONTACT -> validateContact(position, definition);
            case EXTERNAL -> validateExternal(position);
            case CUSTOM -> {
                if (base == null || !providerCodes.contains(base)) {
                    throw BizException.i18n("message.rule.provider.invalid", position);
                }
            }
        }
    }

    /**
     * 校验 ID 列表不为空、不超过上限
     *
     * @param position 规则序号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private void validateIds(int position) {
        if (ids.isEmpty()) {
            throw BizException.i18n("message.rule.ids.empty", position);
        }
        if (ids.size() > MAX_IDS) {
            throw BizException.i18n("message.rule.ids.too-many", position, MAX_IDS);
        }
    }

    /**
     * 校验范围参照：单据须是场景声明过的组织基准，人员须是操作人或场景声明过的人员基准
     *
     * @param position   规则序号
     * @param definition 场景定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private void validateRangeBase(int position, MessageSceneDefinition definition) {
        if (ReceiverRange.BASE_DOCUMENT.equals(rangeBase)) {
            boolean anchored = range.byOrg() ? definition.providesAnchorOrg() : definition.providesAnchorDept();
            if (!anchored) {
                throw BizException.i18n("message.rule.range-base.no-anchor", position);
            }
            return;
        }
        if (isUnknownPersonBase(definition, rangeBase)) {
            throw BizException.i18n("message.rule.range-base.invalid", position);
        }
    }

    /**
     * 校验人员基准是操作人或场景声明过的人员
     *
     * @param position   规则序号
     * @param definition 场景定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private void validatePersonBase(int position, MessageSceneDefinition definition) {
        if (isUnknownPersonBase(definition, base)) {
            throw BizException.i18n("message.rule.base.invalid", position);
        }
    }

    /**
     * 校验外部联系人编码和渠道
     *
     * @param position   规则序号
     * @param definition 场景定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private void validateContact(int position, MessageSceneDefinition definition) {
        boolean declared = definition.contacts().stream().anyMatch(contact -> contact.code().equals(base));
        if (!declared) {
            throw BizException.i18n("message.rule.contact.invalid", position);
        }
        if (channels.isEmpty() || channels.stream().anyMatch(item -> item == null || !item.supportsExternalAddress())) {
            throw BizException.i18n("message.rule.channels.invalid", position);
        }
    }

    /**
     * 校验固定外部地址的渠道和数量；地址格式在加密前由服务层检查
     *
     * @param position 规则序号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private void validateExternal(int position) {
        if (channel == null || !channel.supportsExternalAddress()) {
            throw BizException.i18n("message.rule.channels.invalid", position);
        }
        if (addresses.isEmpty()) {
            throw BizException.i18n("message.rule.addresses.empty", position);
        }
        if (addresses.size() > MAX_ADDRESSES) {
            throw BizException.i18n("message.rule.addresses.too-many", position, MAX_ADDRESSES);
        }
    }

    /**
     * 判断编码是否不属于可用的人员基准
     *
     * @param definition 场景定义
     * @param code       编码
     * @return {@code boolean} 既不是操作人，也不是场景声明过的人员基准时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static boolean isUnknownPersonBase(MessageSceneDefinition definition, String code) {
        return !ReceiverRuleDTO.OPERATOR.equals(code)
            && definition.relatedUsers().stream().noneMatch(related -> related.code().equals(code));
    }

    /**
     * 去掉空值和重复项，保持原有顺序
     *
     * @param values 原始列表
     * @param <T>    元素类型
     * @return {@link List} 去重后的列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static <T> List<T> distinct(List<T> values) {
        return List.copyOf(new LinkedHashSet<>(values.stream().filter(Objects::nonNull).toList()));
    }

    /**
     * 固定外部地址，只保存密文和脱敏值
     *
     * @param id     地址标识，页面修改规则时按它保留原密文
     * @param cipher 地址密文
     * @param mask   脱敏展示值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public record ExternalAddress(String id, String cipher, String mask) implements Serializable {

        @Serial
        private static final long serialVersionUID = 8196892111890144632L;
    }
}
