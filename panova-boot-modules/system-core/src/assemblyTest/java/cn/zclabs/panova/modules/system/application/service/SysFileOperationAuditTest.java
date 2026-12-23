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

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.datascope.write.DataScopeWriteGuard;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssembler;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileOwnerDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileShareDTO;
import cn.zclabs.panova.modules.system.application.guard.FileAccessGuard;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.setting.FileUploadSetting;
import cn.zclabs.panova.modules.system.infrastructure.file.FileObjectStorage;
import cn.zclabs.panova.modules.system.infrastructure.file.FileProperties;
import cn.zclabs.panova.modules.system.infrastructure.file.FileStorageRegistry;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileShareLinkDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.OperationLogEventDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 文件操作只记授权后的业务事实，预览和内部附件删除不重复写入日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
class SysFileOperationAuditTest {

    /** 文件仓储 */
    private final SysFileRepository repository = mock(SysFileRepository.class);

    /** 文件存储入口 */
    private final FileObjectStorage objects = mock(FileObjectStorage.class);

    /**
     * 接收操作日志的分发器，测试从中读取写入的日志
     */
    private final LogDispatcher logDispatcher = mock(LogDispatcher.class);

    /** 操作日志入口 */
    private final OperationLogRecorder audit = OperationLogTestSupport.recorder(logDispatcher);

    /** 上传及分享限制 */
    private final SysSettingValueService settings = mock(SysSettingValueService.class);

    /** 被测文件服务 */
    private final SysFileService service = new SysFileService(repository, mock(SysTenantRepository.class),
        settings, org.mockito.Mockito.mock(SysTenantQuotaService.class),
        audit, mock(SysFileAssembler.class), mock(DataScopeWriteGuard.class), mock(FileAccessGuard.class),
        mock(FileStorageRegistry.class), objects, new FileProperties());

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        source.setDefaultEncoding("UTF-8");
        new I18nUtils(source);
        WorkspaceTestSupport.bindUser(UserContext.ofSystem());
        WorkspaceTestSupport.enter(10L);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        when(settings.getFileUploadSetting(any())).thenReturn(FileUploadSetting.defaultSetting());
    }

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void shareIsRecordedOnTheOwningRecord() {
        SysFile file = file();
        Instant expiry = Instant.parse("2026-10-29T12:00:00Z");
        FileShareLinkDTO link = new FileShareLinkDTO("https://example.test/object?X-Amz-Signature=private-signature", expiry);
        when(repository.findById(1L)).thenReturn(file);
        when(objects.share(eq(file), eq(3600L), anyLong())).thenReturn(link);

        assertThat(service.share(new SysFileShareDTO(1L, 3600))).isSameAs(link);

        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).singleElement().satisfies(event -> {
            assertThat(event.operationType()).isEqualTo(OperationType.EXPORT);
            assertThat(event.bizId()).isEqualTo("7");
            assertThat(event.bizNo()).isEqualTo("SO-7");
            assertThat(event.content()).isEqualTo("生成文件分享链接");
            assertThat(event.extra()).containsEntry("fileId", "1").containsEntry("fileName", "合同.pdf");
        });
    }

    @Test
    void explicitDownloadLogsOnceWhilePreviewAndInternalReadsDoNot() {
        SysFile file = file();
        FileContentDTO content = mock(FileContentDTO.class);
        when(repository.findById(1L)).thenReturn(file);
        when(objects.open(file, null)).thenReturn(content);
        SysFileOwnerDTO owner = new SysFileOwnerDTO("sales", "order", 7L);

        service.getContent(1L, null);
        service.getContent(1L, null, null, false);
        service.getContent(1L, owner, null, false);
        verifyNoInteractions(logDispatcher);

        assertThat(service.getContent(1L, owner, null, true)).isSameAs(content);

        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).singleElement().satisfies(event -> {
            assertThat(event.operationType()).isEqualTo(OperationType.EXPORT);
            assertThat(event.bizId()).isEqualTo("7");
            assertThat(event.bizNo()).isEqualTo("SO-7");
            assertThat(event.content()).isEqualTo("开始下载文件");
        });
    }

    @Test
    void managementDeletionKeepsBusinessAssociationAndDeduplicatesIds() {
        SysFile file = file();
        when(repository.findActiveByIds(List.of(1L))).thenReturn(List.of(file));

        service.remove(null, List.of(1L, 1L));

        // 前端单据操作记录按 extra.files 的 id、name 列出文件
        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).singleElement().satisfies(event -> {
            assertThat(event.operationType()).isEqualTo(OperationType.FILE_REMOVE);
            assertThat(event.bizId()).isEqualTo("7");
            assertThat(event.bizNo()).isEqualTo("SO-7");
            assertThat(JsonUtils.toJson(event.extra())).isEqualTo("{\"files\":[{\"id\":\"1\",\"name\":\"合同.pdf\"}]}");
        });
    }

    @Test
    void managementDeletionGroupsAttachmentsByRecordAndLogsPlainFilesOneByOne() {
        SysFile first = file();
        SysFile second = file();
        second.setId(2L);
        second.setOriginalName("报价.pdf");
        SysFile other = file();
        other.setId(3L);
        other.setBusinessId(8L);
        other.setBusinessNo("SO-8");
        SysFile plain = SysFile.builder().id(4L).tenantId(10L).version(0).deleted(0).originalName("说明.txt")
            .createdBy(UserContextHolder.require().userId()).build();
        when(repository.findActiveByIds(List.of(1L, 2L, 3L, 4L))).thenReturn(List.of(first, second, other, plain));

        service.remove(null, List.of(4L, 3L, 2L, 1L));

        assertThat(OperationLogTestSupport.dispatched(logDispatcher))
            .extracting(OperationLogEventDTO::operationType, OperationLogEventDTO::bizId, OperationLogEventDTO::bizNo,
                OperationLogEventDTO::content, event -> JsonUtils.toJson(event.extra()))
            .containsExactly(
                tuple(OperationType.FILE_REMOVE, "7", "SO-7", "删除附件 2 个",
                    "{\"files\":[{\"id\":\"1\",\"name\":\"合同.pdf\"},{\"id\":\"2\",\"name\":\"报价.pdf\"}]}"),
                tuple(OperationType.FILE_REMOVE, "8", "SO-8", "删除附件 1 个",
                    "{\"files\":[{\"id\":\"3\",\"name\":\"合同.pdf\"}]}"),
                tuple(OperationType.DELETE, "4", null, "从文件管理删除文件", "{}"));
    }

    @Test
    void businessFileDeletionLogsTheSameEntryAsManagementDeletion() {
        SysFile file = file();
        when(repository.findActiveByIds(List.of(1L))).thenReturn(List.of(file));

        service.remove(new SysFileOwnerDTO("sales", "order", 7L), List.of(1L));

        verify(repository).removeAll(List.of(file));
        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).singleElement().satisfies(event -> {
            assertThat(event.operationType()).isEqualTo(OperationType.FILE_REMOVE);
            assertThat(event.bizId()).isEqualTo("7");
            assertThat(event.bizNo()).isEqualTo("SO-7");
            assertThat(JsonUtils.toJson(event.extra())).isEqualTo("{\"files\":[{\"id\":\"1\",\"name\":\"合同.pdf\"}]}");
        });
    }

    /**
     * 创建当前租户的一份订单附件
     *
     * @return {@link SysFile} 未删除的附件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static SysFile file() {
        return SysFile.builder().id(1L).tenantId(10L).version(0).deleted(0)
            .businessModule("sales").businessType("order").businessId(7L).businessNo("SO-7")
            .originalName("合同.pdf").createdBy(UserContextHolder.require().userId()).build();
    }
}
