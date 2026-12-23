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

package cn.zclabs.panova.modules.log.application.guard;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import org.springframework.stereotype.Component;

/**
 * 按当前工作区决定日志可见范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Component
public class LogQueryGuard {

    /**
     * 租户工作区只看本租户 TENANT 行，平台工作区不加可见性条件
     *
     * @return {@link LogQueryScope} 当前作用域
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public LogQueryScope currentScope() {
        if (UserContextHolder.session().isTenant()) {
            return LogQueryScope.tenant(UserContextHolder.tenantId());
        }
        return LogQueryScope.platform();
    }

    /**
     * 接口日志和异常日志只给平台工作区
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public void assertPlatform() {
        if (UserContextHolder.session().isTenant()) {
            throw BizException.i18n("log.query.platform-only");
        }
    }
}
