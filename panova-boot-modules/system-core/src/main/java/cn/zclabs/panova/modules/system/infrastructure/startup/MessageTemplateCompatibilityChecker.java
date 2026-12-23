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

package cn.zclabs.panova.modules.system.infrastructure.startup;

import cn.zclabs.panova.modules.system.application.service.SysMessageSceneService;
import cn.zclabs.panova.modules.system.domain.model.MessageTemplateIssue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 启动时核对各工作区场景关联的模板，场景定义改了变量或渠道后，提前发现不再匹配的模板
 * 关联模板是管理员维护的数据，不满足时只记录告警，不中止启动；发送时仍会改用默认模板或记为失败
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessageTemplateCompatibilityChecker implements ApplicationRunner {

    private final SysMessageSceneService sysMessageSceneService;

    /**
     * 逐条记录不满足场景要求的关联模板
     *
     * @param args 启动参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Override
    public void run(@NonNull ApplicationArguments args) {
        List<MessageTemplateIssue> issues = sysMessageSceneService.listAllTemplateIssues();
        for (MessageTemplateIssue issue : issues) {
            log.warn("[消息模板] 关联模板不满足场景: tenantId={}, scene={}, template={}, reason={}",
                issue.tenantId(), issue.sceneCode(), issue.templateCode(), issue.reason());
        }
        log.info("[消息模板] 关联模板核对完成: issues={}", issues.size());
    }
}
