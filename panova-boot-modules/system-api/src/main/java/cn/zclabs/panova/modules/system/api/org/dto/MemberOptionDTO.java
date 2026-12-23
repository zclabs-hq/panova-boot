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

package cn.zclabs.panova.modules.system.api.org.dto;

import java.io.Serial;
import java.io.Serializable;

/**
 * 工作区有效成员的选项，供选人列表展示
 *
 * @param userId   用户 ID
 * @param name     展示名称，真实姓名优先，其次昵称，最后账号
 * @param account  账号
 * @param deptName 主部门名称；没有主部门时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public record MemberOptionDTO(Long userId, String name, String account, String deptName) implements Serializable {

    @Serial
    private static final long serialVersionUID = 4471902836615223018L;
}
