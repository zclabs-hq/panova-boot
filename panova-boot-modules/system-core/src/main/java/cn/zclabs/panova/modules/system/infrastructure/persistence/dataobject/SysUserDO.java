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

package cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject;

import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeIgnored;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.time.Instant;

/**
 * 系统用户数据对象，映射 sys_user 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@ChangeTracked
@TenantIgnoreTable
@TableName(value = "sys_user", excludeProperty = {"tenantId"})
public class SysUserDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 3483841670767274224L;

    /**
     * 登录账号（展示 / 查询冗余列；登录凭据统一存于 sys_identity，password 列已下线）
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
    @ChangeIgnored
    private String lastLoginIp;

    /**
     * 最后登录时间
     */
    @ChangeIgnored
    private Instant lastLoginTime;

    /**
     * 最后修改密码时间，用于强制密码周期校验
     */
    private Instant lastPasswordUpdateTime;

    /**
     * 下次登录后是否必须先修改密码，1 表示必须，0 表示无需强制修改
     * 用户成功修改密码后由服务端置为 0
     */
    private Integer passwordChangeRequired;

    /**
     * 个人偏好 JSON，仅由 updatePreferencesByMerge 原子合并，实体更新不回写以免覆盖并发变更
     */
    @ChangeIgnored
    @TableField(value = "preferences", updateStrategy = FieldStrategy.NEVER)
    private String preferences;

    /**
     * 当前手写签名的文件 ID，只由 updateSignatureFileId 写入，实体更新不回写，以免资料修改覆盖并发更换的签名
     */
    @TableField(value = "signature_file_id", updateStrategy = FieldStrategy.NEVER)
    private Long signatureFileId;

    /**
     * 平台用户分页附加的活跃租户成员数，其他查询为 0；基础类型 long 保持数字序列化
     */
    @TableField(exist = false)
    private long joinedTenantCount;

    /**
     * 平台用户分页附加的角色标记，存在 tenant_id 为空的角色绑定时为 true，其他查询为 false
     */
    @TableField(exist = false)
    private boolean platformRoleFlag;

    /**
     * 当前租户的成员状态（非表字段）；仅租户用户分页 {@code selectAdvancedPage} 联表填充，其余查询为 null
     */
    @TableField(exist = false)
    private Integer memberStatus;
}
