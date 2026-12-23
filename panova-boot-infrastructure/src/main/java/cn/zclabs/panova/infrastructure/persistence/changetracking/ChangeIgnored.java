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

package cn.zclabs.panova.infrastructure.persistence.changetracking;

import java.lang.annotation.*;

/**
 * 声明普通持久化字段应从变更快照和差异计算中忽略
 * 注解供表目录和启动检查读取，不自动安装或修改数据库触发器，实际记录规则须与触发器忽略列配置一致
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ChangeIgnored {
}
