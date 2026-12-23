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

package cn.zclabs.panova.modules.system.domain.event;

import cn.zclabs.panova.common.event.BaseDomainEvent;

/**
 * 有新消息或新投递待处理，事务提交后让本实例立即处理，不等定时任务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
public class MessageQueuedEvent extends BaseDomainEvent {

}
