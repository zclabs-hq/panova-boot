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
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.infrastructure.datascope.write.DataScopeWriteGuard;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.api.task.TaskCancelledException;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileOwnerDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileTaskResultDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileZipPayloadDTO;
import cn.zclabs.panova.modules.system.application.guard.FileAccessGuard;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.infrastructure.file.FileObjectStorage;
import cn.zclabs.panova.modules.system.infrastructure.file.FileProperties;
import cn.zclabs.panova.modules.system.infrastructure.file.FileStorageRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 打包写入测试：只写仍属于单据的文件、同名文件改名、逐个给出结果、读取时不受文件数据范围限制、取消时停止
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
class SysFileZipTest {

    /** 文件仓储替身 */
    private final SysFileRepository repository = mock(SysFileRepository.class);

    /** 读取原件替身 */
    private final FileObjectStorage objects = mock(FileObjectStorage.class);

    /** 被测用例，打包只用到仓储、读取原件和结果装配 */
    private final SysFileService service = new SysFileService(repository, mock(SysTenantRepository.class),
        mock(SysSettingValueService.class),
        org.mockito.Mockito.mock(SysTenantQuotaService.class), mock(OperationLogRecorder.class, RETURNS_MOCKS),
        new SysFileAssemblerImpl(),
        mock(DataScopeWriteGuard.class), mock(FileAccessGuard.class), mock(FileStorageRegistry.class),
        objects,
        new FileProperties());

    /** 销售订单 7 */
    private final SysFileOwnerDTO owner = new SysFileOwnerDTO("sales", "order", 7L);

    /** zip 写入位置 */
    @TempDir
    private Path directory;

    @BeforeEach
    void setUp() {
        var messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        new I18nUtils(messages);
        LocaleContextHolder.setLocale(Locale.US);
        WorkspaceTestSupport.enter(10L);
        DataScopeContextHolder.set(DataScopeContext.scoped());
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
        UserContextHolder.clear();
        DataScopeContextHolder.clear();
    }

    @Test
    void writesFilesStillAttachedAndNumbersDuplicateNames() throws IOException {
        attached(1L, "a.pdf", "first", 7L);
        attached(2L, "A.pdf", "second", 7L);
        attached(4L, "moved.pdf", "moved", 8L);
        List<String> counts = new ArrayList<>();
        Path target = Files.createTempFile(directory, "r", ".zip");

        List<SysFileTaskResultDTO.File> results = service.writeZip(owner, 10L, List.of(item(1L, "a.pdf"),
            item(3L, "gone.pdf"), item(2L, "A.pdf"), item(4L, "moved.pdf")), target,
            (succeeded, failed) -> counts.add(succeeded + "/" + failed), () -> { });

        assertThat(unzip(target)).containsExactly(Map.entry("a.pdf", "first"), Map.entry("A (2).pdf", "second"));
        String skipped = "The attachment was deleted or moved out of this record";
        assertThat(results).containsExactly(new SysFileTaskResultDTO.File(0, "a.pdf", 1L, null),
            new SysFileTaskResultDTO.File(1, "gone.pdf", 3L, skipped),
            new SysFileTaskResultDTO.File(2, "A.pdf", 2L, null),
            new SysFileTaskResultDTO.File(3, "moved.pdf", 4L, skipped));
        assertThat(counts).containsExactly("1/0", "1/1", "2/1", "2/2");
    }

    @Test
    void cancellationReportedByTheProgressStopsTheZip() throws IOException {
        attached(1L, "a.pdf", "first", 7L);
        BiConsumer<Integer, Integer> cancelled = (succeeded, failed) -> {
            throw new TaskCancelledException(5L);
        };

        assertThatThrownBy(() -> service.writeZip(owner, 10L, List.of(item(1L, "a.pdf"), item(2L, "b.pdf")),
            Files.createTempFile(directory, "r", ".zip"), cancelled, () -> { })).isInstanceOf(TaskCancelledException.class);
    }

    @Test
    void entryNamesDropPathSeparatorsAndNumberDuplicates() {
        Set<String> used = new HashSet<>();

        assertThat(SysFileService.zipEntryName("../x/report.pdf", used)).isEqualTo(".._x_report.pdf");
        assertThat(SysFileService.zipEntryName("README", used)).isEqualTo("README");
        assertThat(SysFileService.zipEntryName("readme", used)).isEqualTo("readme (2)");
        assertThat(SysFileService.zipEntryName("README", used)).isEqualTo("README (3)");
    }

    /**
     * 登记一个工作区 10 的文件及其内容，读取时须已豁免文件数据范围
     *
     * @param id         文件 ID
     * @param name       文件名
     * @param content    文本内容
     * @param businessId 所属销售订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private void attached(Long id, String name, String content, Long businessId) {
        SysFile file = SysFile.builder().originalName(name).tenantId(10L).deleted(0).businessModule("sales")
            .businessType("order").businessId(businessId).build();
        file.setId(id);
        when(repository.findById(eq(id))).thenAnswer(call -> {
            assertThat(DataScopeContextHolder.get().isUnscoped()).isTrue();
            return file;
        });
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        when(objects.open(file, null)).thenReturn(new FileContentDTO(new ByteArrayInputStream(bytes), name,
            "application/pdf", bytes.length, 0, bytes.length, false));
    }

    /**
     * 待打包的文件
     *
     * @param id   文件 ID
     * @param name 文件名
     * @return {@link SysFileZipPayloadDTO.Item} 文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static SysFileZipPayloadDTO.Item item(Long id, String name) {
        return new SysFileZipPayloadDTO.Item(id, name);
    }

    /**
     * 读出 zip 的条目名和文本内容
     *
     * @param target zip 文件
     * @return {@link Map} 条目名到内容，按条目顺序
     * @throws IOException 读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static Map<String, String> unzip(Path target) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        try (InputStream input = Files.newInputStream(target);
             ZipInputStream zip = new ZipInputStream(input, StandardCharsets.UTF_8)) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                entries.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return entries;
    }
}
