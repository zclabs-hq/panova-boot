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

package cn.zclabs.panova.modules.system.api.message.receiver.dto;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.modules.system.api.message.receiver.spi.MessageReceiverProvider;

import java.util.Arrays;
import java.util.List;

/**
 * 场景在代码中声明的默认接收人规则，每条规则只使用所需参数，其余为空
 * <p>
 * 人员基准由场景定义（如订单制单人 {@code creator}、系统内置操作人 {@link #OPERATOR}），内置规则以人员基准为起点：
 * <ul>
 * <li>{@link #related}：人员基准本人</li>
 * <li>{@link #deptLeader}：人员基准所在部门负责人</li>
 * <li>{@link #directLeader}：人员基准的直属上级</li>
 * </ul>
 * 代码默认规则仅支持上述三类以及 {@link #contact}、{@link #custom}；依赖具体工作区 ID 的规则及固定外部地址在页面配置，存于 {@code sys_message_scene.receiver_rules}
 *
 * @param mode     包含或排除
 * @param type     规则类型
 * @param base     按规则类型取其一：人员基准编码、外部联系人编码或扩展规则编码
 * @param level    负责人、直属上级规则向上找几级，1 表示最近的一级
 * @param channels 外部联系人使用的渠道
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record ReceiverRuleDTO(ReceiverRuleMode mode, ReceiverRuleType type, String base,
                              Integer level, List<MessageChannel> channels) {

    /**
     * 系统自动提供的人员基准：点击操作或预约发送的人；系统自动触发、没有操作人时为空
     */
    public static final String OPERATOR = "operator";


    /**
     * 渠道复制为不可变列表，未填写时保持为空
     *
     * @param mode     包含或排除
     * @param type     规则类型
     * @param base     人员基准编码、外部联系人编码或扩展规则编码
     * @param level    向上找几级
     * @param channels 外部联系人使用的渠道
     */
    public ReceiverRuleDTO {
        channels = channels == null ? null : List.copyOf(channels);
    }

    /**
     * 发给人员基准本人，例如订单的制单人
     *
     * @param base 场景声明的人员基准编码，或 {@link #OPERATOR}
     * @return {@link ReceiverRuleDTO} 包含规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static ReceiverRuleDTO related(String base) {
        return new ReceiverRuleDTO(ReceiverRuleMode.INCLUDE, ReceiverRuleType.RELATED, base, null, null);
    }

    /**
     * 发给人员基准所在部门的负责人
     * <p>
     * 从人员基准的主部门开始找；本人就是该部门负责人时，从上级部门开始；没有有效负责人的部门跳过，不计级数
     *
     * @param base  人员基准编码，例如 creator
     * @param level 第几个有负责人的部门，至少为 1；1 表示最近的一个
     * @return {@link ReceiverRuleDTO} 包含规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static ReceiverRuleDTO deptLeader(String base, int level) {
        return new ReceiverRuleDTO(ReceiverRuleMode.INCLUDE, ReceiverRuleType.DEPT_LEADER, base, level, null);
    }

    /**
     * 发给人员基准的直属上级，例如制单人的上级
     * <p>
     * 每一级先找单据所属部门里设置的直属上级，再找主部门里的，都没有时取主部门负责人；完整规则见 {@code SysDirectLeaderApi}
     *
     * @param base  人员基准编码，例如 creator
     * @param level 向上第几级，至少为 1；1 表示直属上级本人，2 表示上级的上级
     * @return {@link ReceiverRuleDTO} 包含规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static ReceiverRuleDTO directLeader(String base, int level) {
        return new ReceiverRuleDTO(ReceiverRuleMode.INCLUDE, ReceiverRuleType.DIRECT_LEADER, base, level, null);
    }

    /**
     * 发给业务发送时传入的外部联系人，例如客户联系人
     *
     * @param base     场景声明的外部联系人编码
     * @param channels 使用的渠道，只能是邮件或短信
     * @return {@link ReceiverRuleDTO} 包含规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static ReceiverRuleDTO contact(String base, MessageChannel... channels) {
        return new ReceiverRuleDTO(ReceiverRuleMode.INCLUDE, ReceiverRuleType.CONTACT, base, null,
            Arrays.asList(channels));
    }

    /**
     * 按业务模块实现的 {@link MessageReceiverProvider} 计算接收人，用于系统内置规则覆盖不到的人员关系
     *
     * @param providerCode {@link MessageReceiverProvider#code()}
     * @return {@link ReceiverRuleDTO} 包含规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static ReceiverRuleDTO custom(String providerCode) {
        return new ReceiverRuleDTO(ReceiverRuleMode.INCLUDE, ReceiverRuleType.CUSTOM, providerCode, null, null);
    }

    /**
     * 转为排除规则，其余参数不变
     *
     * @return {@link ReceiverRuleDTO} 排除规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public ReceiverRuleDTO exclude() {
        return new ReceiverRuleDTO(ReceiverRuleMode.EXCLUDE, type, base, level, channels);
    }
}
