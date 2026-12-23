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

package cn.zclabs.panova.modules.system.domain.model;

import cn.zclabs.panova.modules.system.domain.valueobject.MessageAddress;

/**
 * 计算得到的一个外部接收人
 *
 * @param address  规范化后的地址
 * @param name     收件人姓名，没有时为空
 * @param position 来源规则序号，从 1 开始；业务代码补入时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageExternalReceiver(MessageAddress address, String name, Integer position) {
}
