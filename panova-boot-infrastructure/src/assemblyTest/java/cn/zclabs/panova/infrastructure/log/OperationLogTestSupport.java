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

package cn.zclabs.panova.infrastructure.log;

import cn.zclabs.panova.plugins.log.storage.api.dto.OperationLogEventDTO;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.verify;

/**
 * 业务测试核对操作日志时使用真实记录器，内容按运行时的 i18n 资源翻译，写入交给分发器 mock
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
public final class OperationLogTestSupport {

    private OperationLogTestSupport() {
    }

    /**
     * 创建写入给定分发器的记录器，测试中没有实际事务，每条日志立即交给分发器
     *
     * @param dispatcher 分发器 mock
     * @return {@link OperationLogRecorder} 记录器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public static OperationLogRecorder recorder(LogDispatcher dispatcher) {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        return new OperationLogRecorder(dispatcher, messages);
    }

    /**
     * 按调用顺序取分发器收到的操作日志，没有时返回空列表
     *
     * @param dispatcher 分发器 mock
     * @return {@link List} 操作日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public static List<OperationLogEventDTO> dispatched(LogDispatcher dispatcher) {
        ArgumentCaptor<OperationLogEventDTO> events = ArgumentCaptor.forClass(OperationLogEventDTO.class);
        verify(dispatcher, atLeast(0)).dispatchOperation(events.capture());
        return events.getAllValues();
    }
}
