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

import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.datascope.write.DataScopeWriteGuard;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssembler;
import cn.zclabs.panova.modules.system.application.guard.FileAccessGuard;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.model.FilePurgeBatchResult;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.infrastructure.file.FileObjectStorage;
import cn.zclabs.panova.modules.system.infrastructure.file.FileProperties;
import cn.zclabs.panova.modules.system.infrastructure.file.FileStorageRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.*;

/**
 * 逐个清理后只删除成功项记录，失败不会阻塞同批后续文件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-30
 */
class SysFilePurgeTest {
    @Test
    void failedObjectIsRetainedAndLaterObjectsAreStillPurgedInOrder() {
        SysFileRepository repository = mock(SysFileRepository.class);
        FileObjectStorage storage = mock(FileObjectStorage.class);
        FileProperties properties = new FileProperties();
        SysFile first = SysFile.builder().id(11L).deleted(FlagUtils.toValue(true)).build();
        SysFile failed = SysFile.builder().id(12L).deleted(FlagUtils.toValue(true)).build();
        SysFile last = SysFile.builder().id(13L).deleted(FlagUtils.toValue(true)).build();
        when(repository.findDeletedBatch(10L, properties.getCleanupBatchSize())).thenReturn(
            List.of(first, failed, last));
        when(storage.purge(first)).thenReturn(true);
        when(storage.purge(failed)).thenReturn(false);
        when(storage.purge(last)).thenReturn(true);

        var result = service(repository, storage, properties).purgeDeleted(10L);

        assertThat(result).isEqualTo(new FilePurgeBatchResult(13L, 2, 1));
        var order = inOrder(storage, repository);
        order.verify(storage).purge(first);
        order.verify(storage).purge(failed);
        order.verify(storage).purge(last);
        order.verify(repository).removePurged(List.of(11L, 13L));
    }

    @Test
    void emptyBatchDoesNotMoveCursorOrAccessStorage() {
        SysFileRepository repository = mock(SysFileRepository.class);
        FileObjectStorage storage = mock(FileObjectStorage.class);
        FileProperties properties = new FileProperties();
        when(repository.findDeletedBatch(100L, properties.getCleanupBatchSize())).thenReturn(List.of());

        var result = service(repository, storage, properties).purgeDeleted(100L);

        assertThat(result).isEqualTo(new FilePurgeBatchResult(100L, 0, 0));
        verifyNoInteractions(storage);
    }

    /**
     * 只接通清理用到的仓储、对象存储和配置的文件服务
     *
     * @param repository 文件仓储
     * @param storage    对象存储
     * @param properties 文件配置
     * @return {@link SysFileService} 被测文件服务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-30
     */
    private static SysFileService service(SysFileRepository repository, FileObjectStorage storage,
                                          FileProperties properties) {
        return new SysFileService(repository, mock(SysTenantRepository.class),
            mock(SysSettingValueService.class), org.mockito.Mockito.mock(SysTenantQuotaService.class),
            mock(OperationLogRecorder.class, RETURNS_MOCKS), mock(SysFileAssembler.class),
            mock(DataScopeWriteGuard.class), mock(FileAccessGuard.class),
            mock(FileStorageRegistry.class), storage, properties);
    }
}
