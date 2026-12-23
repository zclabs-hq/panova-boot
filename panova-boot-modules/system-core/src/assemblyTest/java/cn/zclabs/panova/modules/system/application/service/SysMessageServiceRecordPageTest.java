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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageSceneRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageSceneRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 发送记录分页时，只有租户消息需要补充租户名称
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@ExtendWith(MockitoExtension.class)
class SysMessageServiceRecordPageTest {

    @Mock
    private SysMessageRepository sysMessageRepository;

    @Mock
    private SysTenantRepository sysTenantRepository;

    @Mock
    private SysMessageSceneRepository sysMessageSceneRepository;

    @Mock
    private MessageSceneRegistry messageSceneRegistry;

    @InjectMocks
    private SysMessageService service;

    @AfterEach
    void clear() {
        UserContextHolder.clear();
    }

    @Test
    void platformPageReturnsMessagesWithoutLookingUpATenant() {
        WorkspaceTestSupport.enter(null);
        SysMessageQueryDTO query = new SysMessageQueryDTO();
        SysMessageVO message = SysMessageVO.builder().sceneCode("system.manual").build();
        when(sysMessageRepository.findPage(null, query)).thenReturn(RPage.of(1, 20, 1, List.of(message)));

        SysMessageVO result = service.pageMessages(query).data().getFirst();

        assertThat(result.getSceneName()).isEqualTo("system.manual");
        assertThat(result.getTenantName()).isNull();
        assertThat(result.isWritable()).isTrue();
        verifyNoInteractions(sysTenantRepository);
    }

    @Test
    void tenantPageIncludesTheTenantName() {
        Long tenantId = 10L;
        WorkspaceTestSupport.enter(tenantId);
        SysMessageQueryDTO query = new SysMessageQueryDTO();
        SysMessageVO message = SysMessageVO.builder().tenantId(tenantId).build();
        SysTenant tenant = new SysTenant();
        tenant.setId(tenantId);
        tenant.setName("租户 A");
        when(sysMessageRepository.findPage(tenantId, query)).thenReturn(RPage.of(1, 20, 1, List.of(message)));
        when(sysTenantRepository.findByIds(Set.of(tenantId))).thenReturn(List.of(tenant));

        assertThat(service.pageMessages(query).data().getFirst().getTenantName()).isEqualTo("租户 A");
    }
}
