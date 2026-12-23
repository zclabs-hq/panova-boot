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

import cn.zclabs.panova.common.context.*;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.datascope.DataScopeUnscopedAspect;
import cn.zclabs.panova.infrastructure.datascope.write.DataScopeWriteGuard;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.sales.domain.constants.SalesFileTypes;
import cn.zclabs.panova.modules.system.api.enums.FileRemovePolicy;
import cn.zclabs.panova.modules.system.api.file.dto.FileRecordDTO;
import cn.zclabs.panova.modules.system.api.file.spi.FileAccessProvider;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileOwnerDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileShareDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadDTO;
import cn.zclabs.panova.modules.system.application.guard.FileAccessGuard;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.setting.FileUploadSetting;
import cn.zclabs.panova.modules.system.infrastructure.file.*;
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileUploadRulesDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.StoredFileObjectDTO;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.transaction.support.*;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;


import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 用例层租户、归属、并发版本及登记回滚测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-09
 */
class SysFileServiceTest {
    /** 文件仓储替身 */
    private final SysFileRepository repository = mock(SysFileRepository.class);

    /** 文件资源的写范围检查 */
    private final DataScopeWriteGuard writeGuard = mock(DataScopeWriteGuard.class);

    /** 存储注册表替身 */
    private final FileStorageRegistry registry = mock(FileStorageRegistry.class);

    /** 租户存储查询替身 */
    private final SysTenantRepository tenants = mock(SysTenantRepository.class);

    /** 系统设置替身 */
    private final SysSettingValueService settings = mock(SysSettingValueService.class);

    /** 默认上传规则 */
    private static final FileUploadSetting RULES = FileUploadSetting.defaultSetting();

    /** 读取与补偿替身 */
    private final FileObjectStorage objects = mock(FileObjectStorage.class);

    /** 对象装配器 */
    private final SysFileAssembler assembler = mock(SysFileAssembler.class);

    @Test
    void taskResultsAcceptGeneratedExportFormatsOutsideTheUploadRules() {
        TransactionSynchronizationManager.initSynchronization();
        var object = new StoredFileObjectDTO("local", "tenant/10/r", "SO-1.zip", "zip", "application/zip", 1);
        when(objects.storeGenerated(any(), any(), any(), any())).thenReturn(object);
        when(assembler.toNewEntity(any(), any(), any(), any())).thenReturn(file());

        service.createTaskResult(5L, "SO-1.zip", new ByteArrayInputStream(new byte[]{1}));

        ArgumentCaptor<FileUploadRulesDTO> rules = ArgumentCaptor.forClass(FileUploadRulesDTO.class);
        verify(objects).storeGenerated(isNull(), rules.capture(), eq(10L), source("SO-1.zip", null));
        assertThat(rules.getValue().allowedExtensions())
            .containsExactlyInAnyOrder("zip", "pdf", "html", "docx", "xlsx", "csv");
        assertThat(rules.getValue().maxSizeBytes()).isGreaterThan(RULES.maxSizeBytes());
        verify(assembler).toNewEntity(eq(object), eq(SysFileUploadDTO.builder().name("SO-1.zip")
            .businessModule("system").businessType("task").businessId(5L).build()), eq(10L), any());
        verify(objects, never()).store(any(), any(), any(), any());
    }

    @Test
    void zipFilesMustAllBelongToTheRecordWithinTheZipLimits() {
        SysFile first = attachment(1L, 600L);
        SysFile second = attachment(2L, 400L);
        when(repository.findAllById(List.of(2L, 1L))).thenReturn(List.of(first, second));

        assertThat(service.listZipFiles(order(7L), List.of(2L, 1L, 2L))).containsExactly(second, first);

        when(settings.getFileUploadSetting(any())).thenReturn(zipLimits(1, 2048));
        assertRejected(() -> service.listZipFiles(order(7L), List.of(1L, 2L)), "file.zip.too-many");
        first.setSizeBytes(2L * 1024 * 1024 * 1024);
        when(repository.findAllById(List.of(1L))).thenReturn(List.of(first));
        when(settings.getFileUploadSetting(any())).thenReturn(zipLimits(100, 2047));
        assertRejected(() -> service.listZipFiles(order(7L), List.of(1L)), "file.zip.too-large");
        when(settings.getFileUploadSetting(any())).thenReturn(RULES);
        assertRejected(() -> service.listZipFiles(order(8L), List.of(1L)), "common.row.not-accessible");
        assertRejected(() -> service.listZipFiles(order(7L), List.of(1L, 3L)), "common.row.not-accessible");
    }

    /**
     * 断言打包检查以指定原因拒绝
     *
     * @param call       打包检查调用
     * @param messageKey 期望的 i18n 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private static void assertRejected(ThrowingCallable call, String messageKey) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BizException.class,
            error -> assertThat(error.getMessageKey()).isEqualTo(messageKey));
    }

    /**
     * 默认上传规则改掉打包上限
     *
     * @param maxFiles  打包文件数上限
     * @param maxSizeMb 打包总大小上限
     * @return {@link FileUploadSetting} 上传规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static FileUploadSetting zipLimits(int maxFiles, int maxSizeMb) {
        return new FileUploadSetting(RULES.allowedExtensions(), RULES.maxSizeMb(), RULES.maxShareDays(),
            RULES.thumbnailEnabled(), maxFiles, maxSizeMb);
    }

    /**
     * 关联在销售订单 7 上的有效附件
     *
     * @param id        文件 ID
     * @param sizeBytes 文件字节数
     * @return {@link SysFile} 附件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private SysFile attachment(Long id, long sizeBytes) {
        SysFile file = file();
        file.setId(id);
        file.setSizeBytes(sizeBytes);
        file.setBusinessModule("sales");
        file.setBusinessType("order");
        file.setBusinessId(7L);
        return file;
    }

    /** 销售订单的单据权限，默认可读可写 */
    private final FileAccessProvider orderAccess = orderAccess();

    /** 单据文件访问校验，只登记了销售订单 */
    private final FileAccessGuard guard = new FileAccessGuard(new FileAccessRegistry(List.of(orderAccess)));

    /** 被测用例，单据权限使用真实校验组件 */
    private final SysFileService service = new SysFileService(repository, tenants,
        settings, org.mockito.Mockito.mock(SysTenantQuotaService.class),
        mock(OperationLogRecorder.class, RETURNS_MOCKS), assembler, writeGuard, guard, registry, objects,
        new FileProperties());

    @BeforeEach
    void setup() {
        when(settings.getFileUploadSetting(any())).thenReturn(RULES);
        WorkspaceTestSupport.bindUser(UserContext.ofSystem());
        WorkspaceTestSupport.enter(10L);
        DataScopeContextHolder.set(DataScopeContext.scoped());
    }

    @AfterEach
    void clear() {
        UserContextHolder.clear();
        DataScopeContextHolder.clear();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void fileScopeCanIncludeOtherCreatorsWithoutAnExtraManagePermission() {
        SysFile file = file();
        file.setCreatedBy(77L);
        file.setBusinessModule("purchase");
        file.setBusinessType("purchase_invoice");
        file.setBusinessId(22L);
        when(repository.findById(1L)).thenReturn(file);

        service.getById(1L);

        verify(assembler).toVO(file);
        verifyNoInteractions(objects);
    }

    @Test
    void unavailableFileIsRejectedBeforeDownloadOrSharing() {
        assertThatThrownBy(() -> service.getById(1L)).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> service.getContent(1L, null)).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> service.share(new SysFileShareDTO(1L, 3600))).isInstanceOf(BizException.class);
        verifyNoInteractions(objects);
    }

    @Test
    void internalApiKeepsTenantIsolationAndRestoresTheCallerScopeOnFailure() {
        SysFile file = file();
        file.setTenantId(20L);
        when(repository.findById(1L)).thenAnswer(_ -> {
            assertThat(DataScopeContextHolder.get().isUnscoped()).isTrue();
            assertThat(UserContextHolder.tenantId()).isEqualTo(10L);
            return file;
        });
        var api = new SysFileApiService(service, assembler);

        assertThatThrownBy(() -> api.getById(1L)).isInstanceOf(BizException.class);

        assertThat(DataScopeContextHolder.get().isUnscoped()).isFalse();
        verifyNoInteractions(objects);
    }

    @Test
    void internalBatchBypassesFileManagementScopeButKeepsTheRequestedWorkspace() {
        SysFile available = file();
        available.setTenantId(null);
        SysFile deleted = file();
        deleted.setId(2L);
        deleted.setTenantId(null);
        deleted.setDeleted(FlagUtils.toValue(true));
        SysFile otherTenant = file();
        otherTenant.setId(3L);
        when(repository.findAllById(List.of(1L, 2L, 3L))).thenAnswer(_ -> {
            assertThat(DataScopeContextHolder.get().isUnscoped()).isTrue();
            assertThat(UserContextHolder.tenantId()).isNull();
            return List.of(otherTenant, deleted, available);
        });

        assertThat(internalService().getInternalFileMap(List.of(1L, 2L, 3L, 1L), null))
            .containsExactly(Map.entry(available.getId(), available));

        assertThat(UserContextHolder.tenantId()).isEqualTo(10L);
        assertThat(DataScopeContextHolder.get().isUnscoped()).isFalse();
        verify(repository).findAllById(List.of(1L, 2L, 3L));
        verifyNoInteractions(objects);
    }

    @Test
    void emptyInternalBatchDoesNotQueryFiles() {
        assertThat(service.getInternalFileMap(List.of(), 10L)).isEmpty();
        assertThat(service.getInternalFileMap(null, 10L)).isEmpty();

        verifyNoInteractions(repository, objects);
    }

    @Test
    void internalReadRestoresDataAndTenantScopesAfterQueryFailure() {
        when(repository.findAllById(List.of(1L))).thenThrow(new IllegalStateException("query failed"));

        assertThatThrownBy(() -> internalService().getInternalFileMap(List.of(1L), null))
            .isInstanceOf(IllegalStateException.class);

        assertThat(UserContextHolder.tenantId()).isEqualTo(10L);
        assertThat(DataScopeContextHolder.get().isUnscoped()).isFalse();
    }

    @Test
    void internalSingleFileReadChecksOwnershipAndDeletionWithoutFileManagementScope() {
        SysFile file = file();
        SysFileService internal = internalService();
        when(repository.findById(1L)).thenAnswer(_ -> {
            assertThat(DataScopeContextHolder.get().isUnscoped()).isTrue();
            assertThat(UserContextHolder.tenantId()).isEqualTo(10L);
            return file;
        });

        assertThat(internal.getInternalFile(1L, 10L)).isSameAs(file);
        file.setTenantId(20L);
        assertThat(internal.getInternalFile(1L, 10L)).isNull();
        file.setTenantId(10L);
        file.setDeleted(FlagUtils.toValue(true));
        assertThat(internal.getInternalFile(1L, 10L)).isNull();
        assertThat(DataScopeContextHolder.get().isUnscoped()).isFalse();
        verifyNoInteractions(objects);
    }

    @Test
    void otherTenantAndDeletedFilesCannotBeReadOrRebound() {
        SysFile file = file();
        file.setTenantId(20L);
        when(repository.findById(1L)).thenReturn(file);
        assertThatThrownBy(() -> service.getById(1L)).isInstanceOf(BizException.class);
        when(repository.findById(1L)).thenReturn(null);
        assertThatThrownBy(() -> service.unbind(1L, 0)).isInstanceOf(BizException.class);
        verify(repository, never()).updateBinding(any());
    }

    @Test
    void bindingRejectsStaleVersionsButDoesNotRequireBusinessRegistration() {
        SysFile file = file();
        when(repository.findById(1L)).thenReturn(file);
        assertThatThrownBy(() -> service.unbind(1L, 9))
            .isInstanceOf(BizException.class);
        verify(repository, never()).updateBinding(any());

        service.bind(1L, FileBusinessType.of("purchase", "purchase_invoice"), 22L, null, 0);

        assertThat(file.getBusinessModule()).isEqualTo("purchase");
        assertThat(file.getBusinessType()).isEqualTo("purchase_invoice");
        assertThat(file.getBusinessNo()).isNull();
        assertThat(file.getBusinessId()).isEqualTo(22L);
        verify(repository).updateBinding(file);
    }

    @Test
    void unbindClearsEveryBusinessField() {
        SysFile file = file();
        file.bind("sales", "order", 22L, "SO-22", UserContextHolder.require());
        when(repository.findById(1L)).thenReturn(file);

        service.unbind(1L, 0);

        assertThat(file.getBusinessModule()).isNull();
        assertThat(file.getBusinessType()).isNull();
        assertThat(file.getBusinessId()).isNull();
        assertThat(file.getBusinessNo()).isNull();
        verify(repository).updateBinding(file);
    }

    @Test
    void uploadAcceptsCallerMetadataWithoutBusinessProviders() {
        TransactionSynchronizationManager.initSynchronization();
        var object = new StoredFileObjectDTO("local", "tenant/10/new", "file.txt", "txt", "text/plain", 1);
        when(objects.store(any(), any(), any(), any())).thenReturn(object);
        when(assembler.toNewEntity(any(), any(), any(), any())).thenReturn(file());
        var command = SysFileUploadDTO.builder()
            .name("file.txt")
            .businessModule(" purchase ")
            .businessType("purchase_invoice")
            .businessId(22L)
            .businessNo(" INV-22 ")
            .build();

        service.create(command,
            new ByteArrayInputStream(new byte[]{1}));

        verify(objects).store(isNull(), same(RULES), eq(10L), source("file.txt", "INV-22"));
        verify(assembler).toNewEntity(eq(object),
            eq(command.toBuilder().businessModule("purchase").businessNo("INV-22").build()), eq(10L), any());
        verify(repository).save(any());
    }

    @Test
    void uploadUsesTheTenantStorageWhenAssigned() {
        TransactionSynchronizationManager.initSynchronization();
        FileStorage tenantStorage = mock(FileStorage.class);
        when(tenants.findById(10L)).thenReturn(tenant());
        when(registry.getUploadable("tenant-s3")).thenReturn(tenantStorage);
        when(objects.store(any(), any(), any(), any()))
            .thenReturn(new StoredFileObjectDTO("tenant-s3", "tenant/10/new", "file.txt", "txt", "text/plain", 1));
        when(assembler.toNewEntity(any(), any(), any(), any())).thenReturn(file());

        service.create(SysFileUploadDTO.builder().name("file.txt").build(), new ByteArrayInputStream(new byte[]{1}));

        verify(objects).store(same(tenantStorage), same(RULES), eq(10L), source("file.txt", null));
        verify(registry, never()).getDefault();
    }

    @Test
    void uploadUsesTheDefaultStorageWithoutTenantAssignment() {
        TransactionSynchronizationManager.initSynchronization();
        FileStorage defaultStorage = mock(FileStorage.class);
        when(registry.getDefault()).thenReturn(defaultStorage);
        when(objects.store(any(), any(), any(), any()))
            .thenReturn(new StoredFileObjectDTO("local-primary", "tenant/10/new", "file.txt", "txt", "text/plain", 1));
        when(assembler.toNewEntity(any(), any(), any(), any())).thenReturn(file());

        service.create(SysFileUploadDTO.builder().name("file.txt").build(), new ByteArrayInputStream(new byte[]{1}));

        verify(objects).store(same(defaultStorage), same(RULES), eq(10L), source("file.txt", null));
    }

    @Test
    void disabledTenantStorageRejectsUploadsInsteadOfFallingBack() {
        TransactionSynchronizationManager.initSynchronization();
        when(tenants.findById(10L)).thenReturn(tenant());
        when(registry.getUploadable("tenant-s3")).thenThrow(BizException.i18n("file.storage.disabled"));

        assertThatThrownBy(() -> service.create(SysFileUploadDTO.builder().name("file.txt").build(),
            new ByteArrayInputStream(new byte[]{1})))
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("file.storage.disabled");
        verify(registry, never()).getDefault();
        verify(objects, never()).store(any(), any(), any(), any());
        verify(repository, never()).save(any());
    }

    @Test
    void bulkDeleteLocksInStableOrderBeforeSingleWrite() {
        when(repository.findActiveByIds(List.of(1L, 2L, 3L))).thenReturn(List.of(file(), file(), file()));
        service.remove(null, List.of(3L, 1L, 3L, 2L));
        var order = inOrder(repository);
        order.verify(repository).findActiveByIds(List.of(1L, 2L, 3L));
        order.verify(repository).removeAll(argThat(files -> files.size() == 3));
    }

    @Test
    void bulkDeleteRejectsTheWholeBatchWhenAnyFileIsMissing() {
        when(repository.findActiveByIds(List.of(1L, 2L))).thenReturn(List.of(file()));
        assertThatThrownBy(() -> service.remove(null, List.of(1L, 2L))).isInstanceOf(BizException.class);
        verify(repository, never()).removeAll(any());
    }

    @Test
    void businessRemovalFollowsTheRemovePolicyDeclaredOnTheType() {
        var core = new SysFileService(repository, tenants, settings,
            org.mockito.Mockito.mock(SysTenantQuotaService.class),
            mock(OperationLogRecorder.class, RETURNS_MOCKS), assembler, writeGuard, mock(FileAccessGuard.class),
            registry, objects, new FileProperties());

        core.onBusinessRemoved(FileBusinessType.of("sales", "order"), List.of(22L));
        verifyNoInteractions(repository);

        when(repository.findBusinessFiles("sales", "order", List.of(22L)))
            .thenReturn(List.of(attachment(22L)));

        core.onBusinessRemoved(FileBusinessType.of("sales", "order").withRemovePolicy(FileRemovePolicy.REMOVE), List.of(22L, 22L));
        verify(repository).removeAll(argThat(files -> files.size() == 1));
    }

    @Test
    void unbindExceptClearsOnlyFilesNoLongerReferenced() {
        SysFile kept = attachment(22L, 1);
        SysFile dropped = attachment(23L, 1);
        when(repository.findBusinessFiles("sales", "order", List.of(7L))).thenReturn(List.of(kept, dropped));

        // 一次加锁读出整张单据的附件，不再引用的一起清空关联，用一条更新写回
        service.unbindExcept(FileBusinessType.of("sales", "order"), 7L, Set.of(22L));

        verify(repository).unbindAll(List.of(dropped));
        assertThat(dropped.getBusinessId()).isNull();
        assertThat(kept.getBusinessId()).isEqualTo(7L);
    }

    @Test
    void unbindExceptSkipsTheUpdateWhenEveryFileIsKept() {
        when(repository.findBusinessFiles("sales", "order", List.of(7L))).thenReturn(List.of(attachment(22L, 1)));

        service.unbindExcept(FileBusinessType.of("sales", "order"), 7L, Set.of(22L));

        verify(repository, never()).unbindAll(any());
    }

    @Test
    void rollbackAfterStorageSuccessDeletesOnlyTheNewObject() {
        TransactionSynchronizationManager.initSynchronization();
        var object = new StoredFileObjectDTO("local", "tenant/10/new", "file.txt", "txt", "text/plain", 1);
        when(objects.store(any(), any(), any(), any())).thenReturn(object);
        when(assembler.toNewEntity(any(), any(), any(), any())).thenReturn(file());
        doThrow(new IllegalStateException("database failed")).when(repository).save(any());
        var command = SysFileUploadDTO.builder().name("file.txt").build();
        assertThatThrownBy(() -> service.create(command, new ByteArrayInputStream(new byte[]{1}))).isInstanceOf(
            IllegalStateException.class);
        TransactionSynchronizationManager.getSynchronizations()
            .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verify(objects).compensate(object);
    }

    @Test
    void uploadFailureCannotCreateFileRecord() {
        TransactionSynchronizationManager.initSynchronization();
        when(objects.store(any(), any(), any(), any()))
            .thenThrow(BizException.i18n("file.storage.failed"));
        assertThatThrownBy(
            () -> service.create(SysFileUploadDTO.builder().name("file.txt").build(),
                new ByteArrayInputStream(new byte[]{1}))).isInstanceOf(BizException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void moduleUploadRegistersBusinessFieldsAndUsesTheCurrentTenant() {
        TransactionSynchronizationManager.initSynchronization();
        var realAssembler = new SysFileAssemblerImpl();
        var core = new SysFileService(repository, tenants, settings,
            org.mockito.Mockito.mock(SysTenantQuotaService.class),
            mock(OperationLogRecorder.class, RETURNS_MOCKS), realAssembler, writeGuard, mock(FileAccessGuard.class),
            registry, objects, new FileProperties());
        var api = new SysFileApiService(core, realAssembler);
        var object = new StoredFileObjectDTO("local", "tenant/10/new", "archive.txt", "txt", "text/plain", 1);
        when(objects.store(any(), any(), any(), any())).thenReturn(object);
        doAnswer(invocation -> {
            SysFile file = invocation.getArgument(0);
            file.setId(100L);
            return null;
        }).when(repository).save(any());
        FileRecordDTO result = api.module(FileBusinessType.of("sales", "order")).business(22L, "SO-22")
            .create("archive.txt", new byte[]{1});

        assertThat(result.id()).isEqualTo(100L);
        assertThat(result.businessModule()).isEqualTo("sales");
        assertThat(result.businessType()).isEqualTo("order");
        assertThat(result.businessId()).isEqualTo(22L);
        assertThat(result.businessNo()).isEqualTo("SO-22");
        verify(objects).store(isNull(), same(RULES), eq(10L), source("archive.txt", "SO-22"));
        verify(repository).save(argThat(file -> file.getTenantId().equals(10L)));
        assertThat(DataScopeContextHolder.get().isUnscoped()).isFalse();
    }

    @Test
    void businessFileUploadIsRejectedBeforeStoringWithoutWriteAccessOrWithAForeignCategory() {
        SysFileUploadDTO upload = SysFileUploadDTO.builder().name("a.pdf").businessModule("sales")
            .businessType("order").businessId(22L).category("INVOICE").build();

        assertRejected(() -> service.upload(upload, new ByteArrayInputStream(new byte[]{1})),
            "file.category.invalid");
        when(orderAccess.canWrite(22L)).thenReturn(false);
        assertThatThrownBy(() -> service.upload(upload.toBuilder().category("CONTRACT").build(),
            new ByteArrayInputStream(new byte[]{1}))).isInstanceOf(BizException.class);
        verifyNoInteractions(objects);
    }

    @Test
    void businessFileContentOpensOnlyFilesOfTheRequestedRecord() {
        SysFile file = attachment(22L);
        when(repository.findById(1L)).thenReturn(file);

        assertRejected(() -> service.getContent(1L, order(23L), null, false), "common.row.not-accessible");
        assertRejected(() -> service.getContent(1L, new SysFileOwnerDTO("purchase", "order", 22L), null, false),
            "file.business.unsupported");
        when(orderAccess.canRead(22L)).thenReturn(false);
        assertThatThrownBy(() -> service.getContent(1L, order(22L), null, false)).isInstanceOf(BizException.class);
        verifyNoInteractions(objects);

        when(orderAccess.canRead(22L)).thenReturn(true);
        service.getContent(1L, order(22L), "bytes=0-1", false);
        verify(objects).open(file, "bytes=0-1");
    }

    @Test
    void businessFileRemovalRejectsTheWholeBatchWhenAnyFileBelongsElsewhere() {
        when(repository.findActiveByIds(List.of(1L, 2L))).thenReturn(List.of(attachment(22L), attachment(23L)));
        when(repository.findActiveByIds(List.of(1L))).thenReturn(List.of(attachment(22L)));

        assertRejected(() -> service.remove(order(22L), List.of(1L, 2L)), "common.row.not-accessible");
        verify(repository, never()).removeAll(any());
        when(orderAccess.canWrite(22L)).thenReturn(false);
        assertThatThrownBy(() -> service.remove(order(22L), List.of(1L))).isInstanceOf(BizException.class);
        verify(repository, never()).findActiveByIds(List.of(1L));

        when(orderAccess.canWrite(22L)).thenReturn(true);
        service.remove(order(22L), List.of(1L));
        verify(repository).removeAll(argThat(files -> files.size() == 1));
    }

    @Test
    void businessFileEntryIgnoresTheFileDataScopeButKeepsTenantIsolation() {
        SysFile file = attachment(22L);
        file.setTenantId(20L);
        when(repository.findById(1L)).thenAnswer(_ -> {
            assertThat(DataScopeContextHolder.get().isUnscoped()).isTrue();
            assertThat(UserContextHolder.tenantId()).isEqualTo(10L);
            return file;
        });

        assertThatThrownBy(() -> service.getContent(1L, order(22L), null, false)).isInstanceOf(BizException.class);

        assertThat(DataScopeContextHolder.get().isUnscoped()).isFalse();
        verifyNoInteractions(objects);
    }

    @Test
    void filesWithoutABusinessIdKeepTheFileDataScope() {
        when(repository.findById(1L)).thenAnswer(_ -> {
            assertThat(DataScopeContextHolder.get().isUnscoped()).isFalse();
            return file();
        });

        service.getContent(1L, new SysFileOwnerDTO("sales", "order", null), null, false);

        verify(objects).open(any(), isNull());
        verify(orderAccess, never()).canRead(any());
    }

    @Test
    void templateFilesMustBeFreshUploadsOfTheCurrentUserAndReplaceTheOldFile() {
        SysFile bound = attachment(22L);
        bound.setId(2L);
        SysFile otherCreator = file();
        otherCreator.setId(3L);
        otherCreator.setCreatedBy(-99L);
        when(repository.findById(2L)).thenReturn(bound);
        when(repository.findById(3L)).thenReturn(otherCreator);
        assertRejected(() -> service.replaceBusinessFile(SystemFileTypes.TEMPLATE, 5L, 2L),
            "file.business-file.invalid");
        assertRejected(() -> service.replaceBusinessFile(SystemFileTypes.TEMPLATE, 5L, 3L),
            "file.business-file.invalid");
        assertRejected(() -> service.replaceBusinessFile(SystemFileTypes.TEMPLATE, 5L, 4L),
            "file.business-file.invalid");
        verify(repository, never()).updateBinding(any());

        SysFile fresh = file();
        SysFile old = attachment(5L);
        old.setId(9L);
        when(repository.findById(1L)).thenReturn(fresh);
        when(repository.findBusinessFiles("system", "template", List.of(5L))).thenReturn(List.of(old));

        service.replaceBusinessFile(SystemFileTypes.TEMPLATE, 5L, 1L);

        verify(repository).removeAll(argThat(files -> files.size() == 1 && files.getFirst().getId() == 9L));
        assertThat(fresh.getBusinessModule()).isEqualTo("system");
        assertThat(fresh.getBusinessType()).isEqualTo("template");
        assertThat(fresh.getBusinessId()).isEqualTo(5L);
        verify(repository).updateBinding(fresh);
    }

    private SysFileService internalService() {
        AspectJProxyFactory proxyFactory = new AspectJProxyFactory(service);
        proxyFactory.setProxyTargetClass(true);
        proxyFactory.addAspect(DataScopeUnscopedAspect.class);
        return proxyFactory.getProxy();
    }

    private SysFile attachment(Long businessId) {
        SysFile file = file();
        file.setOriginalName("a.pdf");
        file.setBusinessModule("sales");
        file.setBusinessType("order");
        file.setBusinessId(businessId);
        return file;
    }

    /**
     * 销售订单
     *
     * @param id 订单 ID
     * @return {@link SysFileOwnerDTO} 所属单据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private static SysFileOwnerDTO order(Long id) {
        return new SysFileOwnerDTO("sales", "order", id);
    }

    /**
     * 销售订单的单据权限替身，默认可读可写，附件类型按销售订单的声明
     *
     * @return {@link FileAccessProvider} 单据权限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private static FileAccessProvider orderAccess() {
        FileAccessProvider access = mock(FileAccessProvider.class);
        when(access.businessType()).thenReturn(SalesFileTypes.ORDER);
        when(access.canRead(anyLong())).thenReturn(true);
        when(access.canWrite(anyLong())).thenReturn(true);
        return access;
    }

    private SysTenant tenant() {
        SysTenant tenant = new SysTenant();
        tenant.setFileStorageCode("tenant-s3");
        return tenant;
    }

    private SysFile file() {
        return SysFile.builder()
            .id(1L)
            .tenantId(10L)
            .createdBy(UserContextHolder.require().userId())
            .version(0)
            .deleted(0)
            .build();
    }

    /**
     * 匹配名称和业务单号一致的待写入原件，内容流不参与比较
     *
     * @param name       原始名称
     * @param businessNo 业务单号，可为 null
     * @return {@link FileObjectWriter.UploadSource} Mockito 参数匹配占位
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private static FileObjectWriter.UploadSource source(String name, String businessNo) {
        return argThat(source -> name.equals(source.name()) && Objects.equals(businessNo, source.businessNo()));
    }
}
