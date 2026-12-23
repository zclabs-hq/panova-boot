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

package cn.zclabs.panova.modules.system.infrastructure.schedule;

import cn.zclabs.panova.common.context.OriginContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.modules.system.application.service.SysTaskService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

/**
 * 清理任务按中断、到期、删除的顺序执行，满批时继续处理下一批
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-30
 */
class TaskCleanupJobTest {

    @Test
    void runsStepsInOrderAsPlatformAndContinuesFullBatches() {
        SysTaskService service = mock(SysTaskService.class);
        doAnswer(invocation -> {
            assertThat(OriginContextHolder.get()).isNotNull();
            assertThat(UserContextHolder.session().isPlatform()).isTrue();
            return 0;
        }).when(service).failInterrupted();
        when(service.expireDue(anyInt())).thenReturn(200, 3);

        new TaskCleanupJob(service).cleanup();

        var order = inOrder(service);
        order.verify(service).failInterrupted();
        order.verify(service, times(2)).expireDue(200);
        order.verifyNoMoreInteractions();
    }
}
