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
import cn.zclabs.panova.common.util.CollectionUtils;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 业务代码手工补入的接收人：内部用户 ID 和外部地址，外部地址加密保存
 *
 * @param userIds   内部用户 ID
 * @param addresses 外部地址
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageExtraReceivers(List<Long> userIds, List<Address> addresses) implements Serializable {

    @Serial
    private static final long serialVersionUID = -8318738751979577117L;

    /**
     * 空集合，避免读出 null
     *
     * @param userIds   内部用户 ID
     * @param addresses 外部地址
     */
    public MessageExtraReceivers {
        userIds = CollectionUtils.copyList(userIds);
        addresses = CollectionUtils.copyList(addresses);
    }

    /**
     * 一个外部地址
     *
     * @param channel 渠道
     * @param cipher  地址密文
     * @param mask    脱敏值
     * @param name    收件人姓名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public record Address(MessageChannel channel, String cipher, String mask, String name) implements Serializable {

        @Serial
        private static final long serialVersionUID = -3872682525842857249L;
    }
}
