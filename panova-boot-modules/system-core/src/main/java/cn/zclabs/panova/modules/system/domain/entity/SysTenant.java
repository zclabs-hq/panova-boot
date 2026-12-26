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
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.enums.TenantQuotaType;
import cn.zclabs.panova.modules.system.api.enums.TenantStatus;
import cn.zclabs.panova.modules.system.domain.valueobject.TenantQuotas;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/**
 * 租户实体，保存租户资料、所有者及启停状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysTenant extends BaseEntity {

    @Serial
    private static final long serialVersionUID = -4071010104256516872L;

    /**
     * 租户到期日期按上海日界判断，与用户个人时区无关
     */
    public static final String EXPIRATION_ZONE_ID = "Asia/Shanghai";

    /**
     * 租户到期日期使用的固定时区
     */
    public static final ZoneId EXPIRATION_ZONE = ZoneId.of(EXPIRATION_ZONE_ID);

    /**
     * 租户名称（简称）
     */
    private String name;

    /**
     * 租户全称，用于正式抬头等需要完整名称的场景；全局唯一
     */
    private String fullName;

    /**
     * 租户编码，全局唯一
     */
    private String code;

    /**
     * 租户描述
     */
    private String description;

    /**
     * 租户生命周期状态值
     */
    private Integer status;

    /**
     * 所有者用户ID（绑定到 sys_user）
     */
    private Long ownerUserId;

    /**
     * 关联套餐 ID
     */
    private Long planId;

    /**
     * 当前套餐名称，由仓储查询时关联套餐读出，不写回租户表
     */
    private String planName;

    /**
     * 当前套餐的宽限天数，由仓储查询时关联套餐读出，不写回租户表
     */
    private int graceDays;

    /**
     * 租户单独额度，缺少项目表示继承
     */
    private TenantQuotas quotaOverrides;

    /**
     * 当前套餐的配额，由仓储查询时关联套餐读出，不写回租户表
     */
    private TenantQuotas planQuotas;

    /**
     * 到期日期
     */
    private LocalDate expiredDate;

    /**
     * 新文件使用的存储标识，为空时使用平台默认存储
     */
    private String fileStorageCode;

    /**
     * 判断租户当前是否处于 ACTIVE 启用态
     *
     * @return {@code boolean} true 表示启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public boolean isActive() {
        return TenantStatus.ACTIVE.matches(this.status);
    }

    /**
     * 判断租户当前是否处于 ARCHIVED 归档态
     *
     * @return {@code boolean} true 表示归档
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public boolean isArchived() {
        return TenantStatus.ARCHIVED.matches(this.status);
    }

    /**
     * 判断租户是否已过订阅到期日
     * <p>
     * {@code expiredDate} 为到期当日（最后有效日），当前日期晚于该日期加宽限天数时视为到期；未设置到期日表示不限期，永不到期
     *
     * @return {@code boolean} true 表示已到期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public boolean isExpired() {
        return subscriptionState(LocalDate.now(EXPIRATION_ZONE), 0) == SubscriptionState.EXPIRED;
    }

    /**
     * 校验租户已启用且未过到期日及宽限期，登录、切换租户和平台代入前统一调用
     *
     * @throws BizException 租户处于非启用态或已到期时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public void assertEnterable() {
        if (!isActive()) {
            throw BizException.i18n("system.tenant.disabled");
        }
        if (isExpired()) {
            throw BizException.i18n("system.tenant.expired");
        }
    }

    /**
     * 计算宽限期截止日，即到期日加当前套餐宽限天数，该日仍可进入租户
     *
     * @return {@link LocalDate} 宽限期截止日，未设置到期日时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public LocalDate graceUntil() {
        return this.expiredDate == null ? null : this.expiredDate.plusDays(this.graceDays);
    }

    /**
     * 按指定日期判断订阅状态
     * <p>
     * 到期日在今天至未来 {@code expiringWithinDays} 天内（含起止日期）为即将到期；已过到期日但未超过宽限期截止日为宽限期；超过宽限期截止日为已过期；未设置到期日表示不限期
     *
     * @param today              按 {@link #EXPIRATION_ZONE} 计算的当前日期
     * @param expiringWithinDays 即将到期的提前天数
     * @return {@link SubscriptionState} 订阅状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public SubscriptionState subscriptionState(LocalDate today, int expiringWithinDays) {
        if (this.expiredDate == null) {
            return SubscriptionState.ACTIVE;
        }
        if (graceUntil().isBefore(today)) {
            return SubscriptionState.EXPIRED;
        }
        if (this.expiredDate.isBefore(today)) {
            return SubscriptionState.GRACE;
        }
        return this.expiredDate.isAfter(today.plusDays(expiringWithinDays))
            ? SubscriptionState.ACTIVE
            : SubscriptionState.EXPIRING;
    }

    /**
     * 租户订阅状态
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public enum SubscriptionState {
        /**
         * 订阅有效且未进入提醒窗口，或不限期
         */
        ACTIVE,
        /**
         * 订阅有效且即将到期
         */
        EXPIRING,
        /**
         * 已过到期日，仍在宽限期内
         */
        GRACE,
        /**
         * 已超过宽限期，不可再进入租户
         */
        EXPIRED
    }

    /**
     * 单独额度优先，未设置时继承当前套餐，套餐也未设置时不限
     *
     * @param type 配额种类
     * @return {@code long} 生效额度，-1 表示不限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public long quotaLimit(TenantQuotaType type) {
        TenantQuotas overrides = Objects.requireNonNullElseGet(this.quotaOverrides, TenantQuotas::empty);
        return overrides.limitOf(type, this.planQuotas);
    }
}
