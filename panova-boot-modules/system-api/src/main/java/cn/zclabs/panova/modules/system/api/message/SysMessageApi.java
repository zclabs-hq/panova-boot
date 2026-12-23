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

package cn.zclabs.panova.modules.system.api.message;

import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.api.message.dto.MessageTemplateOptionDTO;

import java.util.Collection;
import java.util.List;

/**
 * 消息中心对其他模块开放的发送入口
 * <p>
 * 发送在业务事务提交后进入队列，业务事务回滚时不产生消息；同一场景和业务键重复调用只生成一条消息
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
public interface SysMessageApi {

    /**
     * 按场景发送消息
     *
     * @param command 发送参数
     * @return {@link Long} 消息 ID；同一业务键重复调用时返回已有消息的 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    Long send(MessageSendCommandDTO command);

    /**
     * 当前工作区一个场景的可用模板：场景的预置模板加上场景关联的模板，供业务配置发送时选用的模板
     *
     * @param sceneCode 场景编码
     * @return {@link List} 可用模板，预置模板在前，其余按关联顺序
     * @throws cn.zclabs.panova.common.exception.BizException 场景不存在或不使用模板时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    List<MessageTemplateOptionDTO> listTemplateOptions(String sceneCode);

    /**
     * 把这些用户在当前工作区、该场景下业务键以前缀开头的未读站内信记为已读，供业务办结待办后调用
     * <p>
     * 前缀按字面匹配，不支持通配符；未发送完成的站内信同样记为已读，尚未生成投递的消息和邮件、短信不受影响；
     * 在调用方的事务中执行，提交后提示有变化的用户刷新未读数
     *
     * @param sceneCode    场景编码
     * @param bizKeyPrefix 业务键前缀，不能为空
     * @param userIds      接收用户，为空时不处理
     * @throws cn.zclabs.panova.common.exception.BizException 业务键前缀为空时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    void readByBizKeyPrefix(String sceneCode, String bizKeyPrefix, Collection<Long> userIds);
}
