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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.util.FlagUtils;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 渠道账号，只由平台维护
 * <p>
 * 场景配置和投递通过编码引用账号；配置分为普通配置和逐项加密的密钥配置，均以 JSON 保存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysMessageChannel extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 3381092746512870214L;

    /**
     * 账号编码，创建后不可修改
     */
    private String code;

    /**
     * 显示名称
     */
    private String name;

    /**
     * 渠道类型，EMAIL 或 SMS
     */
    private String channelType;

    /**
     * 驱动标识，例如 smtp、aliyun-sms
     */
    private String provider;

    /**
     * 是否该类型的默认账号，0 否，1 是
     */
    private Integer isDefault;

    /**
     * 状态，0 停用，1 启用
     */
    private Integer status;

    /**
     * 非密钥配置 JSON
     */
    private String config;

    /**
     * 密钥配置 JSON，值逐项加密
     */
    private String secretConfig;

    /**
     * 每分钟发送上限，为空表示不限
     */
    private Integer rateLimit;

    /**
     * 备注
     */
    private String remark;

    /**
     * 是否已启用
     *
     * @return {@code boolean} 启用为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public boolean enabled() {
        return CommonStatus.ENABLED.matches(status);
    }

    /**
     * 是否该类型的默认账号
     *
     * @return {@code boolean} 默认账号为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public boolean defaultAccount() {
        return FlagUtils.isTrue(isDefault);
    }

    /**
     * 账号是否属于指定渠道
     *
     * @param channel 渠道
     * @return {@code boolean} 渠道类型一致为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public boolean belongsTo(MessageChannel channel) {
        return channel != null && channel.name().equals(channelType);
    }
}
