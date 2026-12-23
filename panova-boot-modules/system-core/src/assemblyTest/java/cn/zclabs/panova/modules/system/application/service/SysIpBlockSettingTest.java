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
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingValueSaveDTO;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingValueRepository;
import cn.zclabs.panova.modules.system.domain.setting.IpBlockSetting;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.oauth.OAuthLoginRegistry;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 保存 IP 黑名单时逐条检查地址：提示带上出问题的地址，同一网段的不同写法算重复，不能拉黑管理员当前的 IP
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
class SysIpBlockSettingTest {

    /**
     * 管理员当前的 IP
     */
    private static final String ADMIN_IP = "198.51.100.9";

    /**
     * 校验器工厂
     */
    private final ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory();

    /**
     * 设置取值仓储替身
     */
    private final SysSettingValueRepository repository = mock(SysSettingValueRepository.class);

    /**
     * 被测用例
     */
    private SysSettingValueService service;

    @BeforeEach
    void setUp() {
        service = new SysSettingValueService(mock(SysFileRepository.class), repository,
            mock(OperationLogRecorder.class, RETURNS_MOCKS), mock(SysSettingDefinitionService.class),
            mock(SysSettingAssembler.class),
            mock(SettingViewCache.class), mock(SecretCipher.class), validatorFactory.getValidator(),
            mock(OAuthLoginRegistry.class), mock(CapabilityRegistry.class));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(ADMIN_IP);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        WorkspaceTestSupport.enter(null);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
        UserContextHolder.clear();
        validatorFactory.close();
    }

    @Test
    void emptyAddressIsRejected() {
        assertRejected("system.setting.ip-block.address-required", rule(" ", null));
    }

    @Test
    void invalidAddressIsNamedInTheMessage() {
        BizException ex = save(rule("203.0.113.7", null), rule("203.0.113.300", "写错了"));

        assertThat(ex.getMessageKey()).isEqualTo("system.setting.ip-block.address-invalid");
        assertThat(ex.getMessageArgs()).containsExactly("203.0.113.300");
    }

    @Test
    void sameRangeWrittenDifferentlyIsDuplicate() {
        BizException ex = save(rule("192.168.1.0/24", null), rule(" 192.168.1.5/24 ", null));

        assertThat(ex.getMessageKey()).isEqualTo("system.setting.ip-block.address-duplicate");
        assertThat(ex.getMessageArgs()).containsExactly("192.168.1.5/24");
    }

    @Test
    void rangeCoveringTheCurrentIpIsRejected() {
        BizException ex = save(rule("203.0.113.7", null), rule("198.51.100.0/24", "整段拉黑"));

        assertThat(ex.getMessageKey()).isEqualTo("system.setting.ip-block.self-blocked");
        assertThat(ex.getMessageArgs()).containsExactly(ADMIN_IP, "198.51.100.0/24");
    }

    @Test
    void ruleFieldsAreStillCheckedByBeanValidation() {
        assertRejected("system.setting.value.content-invalid", rule("203.0.113.7", "备".repeat(101)));
    }

    @Test
    void ruleCountIsCapped() {
        List<Map<String, Object>> rules = IntStream.rangeClosed(0, IpBlockSetting.MAX_RULES)
            .mapToObj(i -> rule("10.0.%d.%d".formatted(i / 256, i % 256), null))
            .toList();

        assertThat(saveRules(rules).getMessageKey()).isEqualTo("system.setting.value.content-invalid");
    }

    /**
     * 断言保存被拒绝且没有写库
     *
     * @param messageKey 期望的提示 key
     * @param rules      提交的规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @SafeVarargs
    private void assertRejected(String messageKey, Map<String, Object>... rules) {
        assertThat(save(rules).getMessageKey()).isEqualTo(messageKey);
    }

    /**
     * 按顺序保存多条规则并返回拒绝原因
     *
     * @param rules 提交的规则
     * @return {@link BizException} 保存被拒绝时的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @SafeVarargs
    private BizException save(Map<String, Object>... rules) {
        return saveRules(List.of(rules));
    }

    /**
     * 保存 IP 黑名单并返回拒绝原因，确认被拒绝时没有写库
     *
     * @param rules 提交的规则
     * @return {@link BizException} 保存被拒绝时的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private BizException saveRules(List<Map<String, Object>> rules) {
        SysSettingValueSaveDTO saveDTO = new SysSettingValueSaveDTO(
            IpBlockSetting.SETTING_KEY, Map.of("rules", rules), null, null, null, null, null);
        Throwable thrown = catchThrowable(() -> service.savePlatform(saveDTO));
        assertThat(thrown).isInstanceOf(BizException.class);
        verify(repository, never()).save(any());
        verify(repository, never()).update(any());
        return (BizException) thrown;
    }

    /**
     * 构造一条提交的规则
     *
     * @param address 地址
     * @param remark  备注
     * @return {@link Map} 规则字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static Map<String, Object> rule(String address, String remark) {
        Map<String, Object> rule = new HashMap<>();
        rule.put("address", address);
        rule.put("remark", remark);
        return rule;
    }
}
