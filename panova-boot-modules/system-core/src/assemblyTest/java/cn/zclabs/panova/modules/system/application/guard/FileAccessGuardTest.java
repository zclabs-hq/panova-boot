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

package cn.zclabs.panova.modules.system.application.guard;

import cn.zclabs.panova.modules.sales.domain.constants.SalesFileTypes;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.file.spi.FileAccessProvider;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileOwnerDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.infrastructure.file.FileAccessRegistry;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 单据文件守卫测试：带单据 ID 时按单据读写权限放行并核对归属，附件类型须属于该业务，不带单据 ID 时不拦
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
class FileAccessGuardTest {

    /** 被测守卫，销售订单声明了附件类型，sales:quote 没有声明 */
    private FileAccessGuard guard;

    @BeforeEach
    void setUp() {
        var messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        new I18nUtils(messages);
        guard = new FileAccessGuard(new FileAccessRegistry(
            List.of(access(SalesFileTypes.ORDER), access(FileBusinessType.of("sales", "quote")))));
    }

    @Test
    void recordsAreCheckedByTheirOwnModule() {
        assertThat(guard.checkRead(owner("order", 7L))).isEqualTo(SalesFileTypes.ORDER);
        assertThat(guard.checkWrite(owner("order", 7L))).isEqualTo(SalesFileTypes.ORDER);
        assertThatThrownBy(() -> guard.checkRead(owner("order", 8L))).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> guard.checkWrite(owner("order", 9L))).isInstanceOf(BizException.class);
        assertRejected(() -> guard.checkRead(owner("invoice", 7L)), "file.business.unsupported");
    }

    @Test
    void requestsWithoutARecordAreLeftToTheFileDataScope() {
        assertThat(guard.checkRead(null)).isNull();
        assertThat(guard.checkWrite(owner("invoice", null))).isNull();
        guard.checkAttached(SysFile.builder().build(), owner("order", null));
    }

    @Test
    void filesMustBeAttachedToTheRequestedRecord() {
        SysFile file = SysFile.builder().businessModule("sales").businessType("order").businessId(7L).build();

        guard.checkAttached(file, owner("order", 7L));
        assertRejected(() -> guard.checkAttached(file, owner("order", 8L)), "common.row.not-accessible");
        assertRejected(() -> guard.checkAttached(file, owner("quote", 7L)), "common.row.not-accessible");
    }

    @Test
    void categoryMustBeDeclaredByTheBusiness() {
        assertThat(guard.checkCategory(SalesFileTypes.ORDER, "CONTRACT")).isEqualTo("CONTRACT");
        assertThat(guard.checkCategory(SalesFileTypes.ORDER, " ")).isNull();
        assertThat(guard.checkCategory(null, null)).isNull();
        assertRejected(() -> guard.checkCategory(SalesFileTypes.ORDER, "INVOICE"), "file.category.invalid");
        assertRejected(() -> guard.checkCategory(FileBusinessType.of("sales", "quote"), "CONTRACT"),
            "file.category.invalid");
        assertRejected(() -> guard.checkCategory(null, "CONTRACT"), "file.category.invalid");
    }

    /**
     * 断言以指定原因拒绝
     *
     * @param call       校验调用
     * @param messageKey 期望的 i18n 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static void assertRejected(ThrowingCallable call, String messageKey) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BizException.class,
            error -> assertThat(error.getMessageKey()).isEqualTo(messageKey));
    }

    /**
     * 能读写单据 7、只能读单据 9、不能读单据 8 的访问判断
     *
     * @param type 负责的业务类型
     * @return {@link FileAccessProvider} 模拟的访问判断
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static FileAccessProvider access(FileBusinessType type) {
        FileAccessProvider provider = mock(FileAccessProvider.class);
        when(provider.businessType()).thenReturn(type);
        when(provider.canRead(7L)).thenReturn(true);
        when(provider.canRead(9L)).thenReturn(true);
        when(provider.canWrite(7L)).thenReturn(true);
        return provider;
    }

    /**
     * 销售模块的单据
     *
     * @param type       业务类型
     * @param businessId 单据 ID，可为空
     * @return {@link SysFileOwnerDTO} 所属单据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static SysFileOwnerDTO owner(String type, Long businessId) {
        return new SysFileOwnerDTO("sales", type, businessId);
    }
}
