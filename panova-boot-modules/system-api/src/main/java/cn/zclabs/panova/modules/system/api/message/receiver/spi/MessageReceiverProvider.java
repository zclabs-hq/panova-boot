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

package cn.zclabs.panova.modules.system.api.message.receiver.spi;

import cn.zclabs.panova.modules.system.api.message.receiver.dto.MessageReceiverContextDTO;

import java.util.Collection;

/**
 * 接收人扩展规则，由业务模块实现并注册为 Spring Bean，处理固定规则覆盖不到的人员关系，例如项目成员、客户团队
 * <p>
 * 实现声明自己的编码、名称和适用场景；对应场景的规则类型下拉框中会出现该选项，规则以 {@code CUSTOM} 类型引用编码
 * 返回的用户由消息中心统一过滤为当前工作区的有效成员并去重
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public interface MessageReceiverProvider {

    /**
     * 扩展规则编码，全局唯一，保存在规则的 {@code base} 中
     *
     * @return {@link String} 编码，例如 {@code project.members}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    String code();

    /**
     * 显示名称的 i18n 键
     *
     * @return {@link String} i18n 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    String nameKey();

    /**
     * 是否适用于指定场景
     *
     * @param sceneCode 场景编码
     * @return {@code boolean} true 表示该场景可以配置本规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    boolean supports(String sceneCode);

    /**
     * 按业务上下文列出接收人
     *
     * @param context 业务上下文
     * @return {@link Collection} 用户 ID；没有时返回空集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    Collection<Long> listUserIds(MessageReceiverContextDTO context);
}
