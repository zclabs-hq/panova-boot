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
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.domain.enums.UserAccount;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.apache.commons.lang3.ObjectUtils;

import java.io.Serial;
import java.time.Instant;
import java.util.Objects;

/**
 * 系统用户领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysUser extends BaseEntity {

    @Serial
    private static final long serialVersionUID = -2569550624540383504L;

    /**
     * 登录账号（展示 / 查询冗余列；登录凭据统一存于 sys_identity，密码列已下线）
     */
    private String account;

    /**
     * 昵称
     */
    private String nickname;

    /**
     * 真实姓名
     */
    private String realName;

    /**
     * 邮箱
     */
    private String email;

    /**
     * 手机号
     */
    private String phone;

    /**
     * 头像地址
     */
    private String avatar;

    /**
     * 性别：0-未知 1-男 2-女
     */
    private Integer gender;

    /**
     * 状态：0-禁用 1-启用
     */
    private Integer status;

    /**
     * 最后登录IP
     */
    private String lastLoginIp;

    /**
     * 最后登录时间
     */
    private Instant lastLoginTime;

    /**
     * 最后修改密码时间
     */
    private Instant lastPasswordUpdateTime;

    /**
     * 是否必须在下次登录后先修改密码，1 表示必须，0 表示无需强制修改
     * 种子账号可在初始化时设为 1，启用重置后强制修改的策略时，管理员重置密码会将该值设为 1
     * 用户成功修改密码后置为 0
     */
    private Integer passwordChangeRequired;

    /**
     * 个人偏好覆盖（部分 JSON 字符串），仅保存用户显式修改过的字段；
     * null 表示完全继承租户/平台默认；实体上只用于读取，
     * 写入统一走 {@code SysUserRepository#updatePreferencesByMerge} 的数据库端原子合并
     */
    private String preferences;

    /**
     * 当前手写签名的文件 ID，没有签名时为空；实体上只用于读取，写入走 {@code SysUserRepository#updateSignatureFileId}
     */
    private Long signatureFileId;

    /**
     * 判断用户是否未处于启用状态
     *
     * @return {@code boolean} 状态不是启用时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isDisabled() {
        return !CommonStatus.ENABLED.matches(this.status);
    }

    /**
     * 检查用户处于启用状态，登录、刷新令牌和重建用户上下文前调用
     *
     * @throws BizException 用户未启用时抛出 ACCOUNT_DISABLED
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public void assertEnabled() {
        if (isDisabled()) {
            throw BizException.of(ResultCode.ACCOUNT_DISABLED);
        }
    }

    /**
     * 检查用户允许删除，受保护账号 admin（不区分大小写）禁止删除
     *
     * @throws BizException 用户为受保护账号时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public void assertRemovable() {
        if (UserAccount.isAdmin(account)) {
            throw BizException.i18n("system.user.builtin.admin-delete-forbidden");
        }
    }

    /**
     * 密码年龄的起算时间：以最近改密时间为准，历史用户没有改密记录时回退建号时间，避免空值漏判或误判
     * 仓储筛选到期提醒用户时按同一规则写在查询条件里，改动这里要同步改 {@code SysUserRepository#findPasswordExpiringUsers}
     *
     * @return {@link Instant} 起算时间；两者都为空时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public Instant passwordAnchor() {
        return ObjectUtils.getIfNull(lastPasswordUpdateTime, this::getCreatedAt);
    }

    /**
     * 判断当前用户下次登录后是否必须先修改密码
     *
     * @return {@code boolean} 标记为 1 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isPasswordChangeRequired() {
        return Objects.equals(passwordChangeRequired, 1);
    }
}
