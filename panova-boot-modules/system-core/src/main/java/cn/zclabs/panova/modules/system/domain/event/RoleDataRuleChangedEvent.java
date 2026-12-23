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

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

import java.io.Serial;

/**
 * 角色数据规则保存后发布，用来清掉各实例上的规则快照
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
public class RoleDataRuleChangedEvent extends ApplicationEvent {

    @Serial
    private static final long serialVersionUID = -1302925269023688657L;

    /**
     * 角色 ID
     */
    private final Long roleId;

    /**
     * 角色所属租户，平台角色为 {@code null}
     */
    private final Long tenantId;

    /**
     * @param source   发布方
     * @param roleId   被替换规则的角色
     * @param tenantId 角色所属租户，平台角色为 {@code null}
     */
    public RoleDataRuleChangedEvent(Object source, Long roleId, Long tenantId) {
        super(source);
        this.roleId = roleId;
        this.tenantId = tenantId;
    }
}
