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

package cn.zclabs.panova.modules.system.infrastructure.security;

import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.i18n.I18nTestSupport;
import cn.zclabs.panova.infrastructure.security.AuthRedisKeys;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import cn.zclabs.panova.modules.system.api.message.SysMessageApi;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.application.service.SysMessageSceneService;
import cn.zclabs.panova.modules.system.application.service.SysSettingValueService;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.enums.LoginRiskType;
import cn.zclabs.panova.modules.system.domain.event.LoginSucceededEvent;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneRuntime;
import cn.zclabs.panova.modules.system.domain.repository.SysLoginSessionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.setting.LoginIdentitySetting;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAuthMessageSceneProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 异地与新设备登录风险预警测试：首次登录不误报、同地同设备不报警、异地与新设备首次触发及 30 分钟去重、开关控制
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class SysLoginRiskAlertListenerTest {

    /**
     * 示例 macOS Chrome 浏览器 UA
     */
    private static final String MAC_CHROME_UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36";

    /**
     * 示例 Windows 10/11 (x64) Edge 浏览器 UA
     */
    private static final String WIN_EDGE_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0";

    /**
     * 示例 Windows 10/11 (ARM64) Edge 浏览器 UA
     */
    private static final String WIN_ARM_EDGE_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; ARM64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0";

    /**
     * 示例 Linux (x86_64) Chrome 浏览器 UA
     */
    private static final String LINUX_CHROME_UA =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36";

    /**
     * 示例 iPhone Safari UA
     */
    private static final String IPHONE_SAFARI_UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) Safari/604.1";

    /**
     * 示例 iPad Safari UA
     */
    private static final String IPAD_SAFARI_UA =
        "Mozilla/5.0 (iPad; CPU OS 17_0 like Mac OS X) Safari/604.1";

    /**
     * 示例 Android Pixel 8 Chrome UA
     */
    private static final String ANDROID_PIXEL_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/AP1A.240305.019) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36";

    /**
     * 示例 Android Samsung S23 Ultra Chrome UA
     */
    private static final String ANDROID_SAMSUNG_UA =
        "Mozilla/5.0 (Linux; U; Android 13; zh-cn; SM-S918B Build/TP1A.220624.014) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36";

    /**
     * 基准登录时间
     */
    private static final Instant LOGIN_TIME = Instant.parse("2026-12-06T04:00:00Z");

    /**
     * Redis 替身
     */
    private RedisClient redisClient;

    /**
     * 登录会话仓储替身
     */
    private SysLoginSessionRepository sessionRepository;

    /**
     * 租户仓储替身
     */
    private SysTenantRepository tenantRepository;

    /**
     * 系统设置服务替身
     */
    private SysSettingValueService settingValueService;

    /**
     * 消息场景服务替身
     */
    private SysMessageSceneService sceneService;

    /**
     * 消息发送接口替身
     */
    private SysMessageApi messageApi;

    /**
     * 被测监听器
     */
    private SysLoginRiskAlertListener listener;

    @BeforeEach
    void setUp() {
        I18nTestSupport.initialize();
        redisClient = mock(RedisClient.class);
        sessionRepository = mock(SysLoginSessionRepository.class);
        tenantRepository = mock(SysTenantRepository.class);
        settingValueService = mock(SysSettingValueService.class);
        sceneService = mock(SysMessageSceneService.class);
        messageApi = mock(SysMessageApi.class);

        when(settingValueService.getPlatformLoginIdentitySetting()).thenReturn(LoginIdentitySetting.defaultSetting());
        MessageSceneRuntime enabledScene = mock(MessageSceneRuntime.class);
        when(enabledScene.enabled()).thenReturn(true);
        when(sceneService.getRuntimeScene(SysAuthMessageSceneProvider.LOGIN_UNUSUAL.code())).thenReturn(enabledScene);

        listener = new SysLoginRiskAlertListener(
            redisClient, sessionRepository, tenantRepository, settingValueService, sceneService, messageApi);
    }

    @Test
    void firstLoginDoesNotTriggerFalseAlert() {
        when(sessionRepository.findRecentByUserId(eq(7L), any(Instant.class), eq(100L), anyInt()))
            .thenReturn(List.of());

        listener.onLoginSucceeded(new LoginSucceededEvent(
            100L, 7L, null, LoginDevice.WEB, "203.0.113.10", "中国|浙江|杭州|电信", MAC_CHROME_UA, LOGIN_TIME));

        verify(messageApi, never()).send(any());
        verify(redisClient, never()).setIfAbsent(anyString(), anyString(), any());
    }

    @Test
    void sameCityAndSameDeviceDoesNotAlertEvenWhenIspOrBrowserMinorVersionChanges() {
        SysLoginSession previous = SysLoginSession.builder()
            .id(99L)
            .userId(7L)
            .loginDevice(LoginDevice.WEB.name())
            .clientRegion("中国|浙江|杭州|联通")
            .userAgent("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/130.0.0.0 Safari/537.36")
            .build();
        when(sessionRepository.findRecentByUserId(eq(7L), any(Instant.class), eq(100L), anyInt()))
            .thenReturn(List.of(previous));

        listener.onLoginSucceeded(new LoginSucceededEvent(
            100L, 7L, null, LoginDevice.WEB, "203.0.113.11", "中国|浙江|杭州|电信", MAC_CHROME_UA, LOGIN_TIME));

        verify(messageApi, never()).send(any());
    }

    @Test
    void unusualRegionTriggersOnceAndDeduplicatesWithin30Minutes() {
        SysLoginSession previous = SysLoginSession.builder()
            .id(99L)
            .userId(7L)
            .loginDevice(LoginDevice.WEB.name())
            .clientRegion("中国|浙江|杭州|电信")
            .userAgent(MAC_CHROME_UA)
            .build();
        when(sessionRepository.findRecentByUserId(eq(7L), any(Instant.class), any(), anyInt()))
            .thenReturn(List.of(previous));
        when(redisClient.setIfAbsent(anyString(), eq("1"), eq(Duration.ofMinutes(30))))
            .thenReturn(Boolean.TRUE, Boolean.FALSE);
        SysTenant tenant = mock(SysTenant.class);
        when(tenant.getName()).thenReturn("华东租户");
        when(tenantRepository.findById(20L)).thenReturn(tenant);

        LoginSucceededEvent first = new LoginSucceededEvent(
            100L, 7L, 20L, LoginDevice.WEB, "198.51.100.8", "中国|北京|北京|联通", MAC_CHROME_UA, LOGIN_TIME);
        LoginSucceededEvent second = new LoginSucceededEvent(
            101L, 7L, 20L, LoginDevice.WEB, "198.51.100.9", "中国|北京|北京|移动", MAC_CHROME_UA, LOGIN_TIME.plusSeconds(60));

        listener.onLoginSucceeded(first);
        listener.onLoginSucceeded(second);

        ArgumentCaptor<MessageSendCommandDTO> captor = ArgumentCaptor.forClass(MessageSendCommandDTO.class);
        verify(messageApi, times(1)).send(captor.capture());
        MessageSendCommandDTO sent = captor.getValue();
        assertThat(sent.sceneCode()).isEqualTo(SysAuthMessageSceneProvider.LOGIN_UNUSUAL.code());
        assertThat(sent.userIds()).containsExactly(7L);
        assertThat(sent.variables())
            .containsEntry("riskType", LoginRiskType.NEW_REGION)
            .containsEntry("workspaceName", "华东租户")
            .containsEntry("clientIp", "198.51.100.8")
            .containsEntry("clientRegion", "中国|北京|北京|联通")
            .containsEntry("loginDevice", "WEB")
            .containsEntry("deviceSummary", "macOS / Chrome");
    }

    @Test
    void newDeviceInSameCityTriggersNewDeviceAlert() {
        SysLoginSession previous = SysLoginSession.builder()
            .id(99L)
            .userId(7L)
            .loginDevice(LoginDevice.WEB.name())
            .clientRegion("中国|浙江|杭州|电信")
            .userAgent(MAC_CHROME_UA)
            .build();
        when(sessionRepository.findRecentByUserId(eq(7L), any(Instant.class), eq(100L), anyInt()))
            .thenReturn(List.of(previous));
        when(redisClient.setIfAbsent(anyString(), eq("1"), eq(Duration.ofMinutes(30)))).thenReturn(Boolean.TRUE);

        listener.onLoginSucceeded(new LoginSucceededEvent(
            100L, 7L, null, LoginDevice.WEB, "203.0.113.10", "中国|浙江|杭州|电信", WIN_EDGE_UA, LOGIN_TIME));

        ArgumentCaptor<MessageSendCommandDTO> captor = ArgumentCaptor.forClass(MessageSendCommandDTO.class);
        verify(messageApi).send(captor.capture());
        assertThat(captor.getValue().variables())
            .containsEntry("riskType", LoginRiskType.NEW_DEVICE)
            .containsEntry("deviceSummary", "Windows 10/11 (x64) / Edge");
    }

    @Test
    void distinguishesOsFormFactorArchitectureBrowserAndAndroidModel() {
        assertNewDeviceAlert(LINUX_CHROME_UA, MAC_CHROME_UA, "macOS / Chrome");
        assertNewDeviceAlert(WIN_EDGE_UA, WIN_ARM_EDGE_UA, "Windows 10/11 (ARM64) / Edge");
        assertNewDeviceAlert(IPHONE_SAFARI_UA, IPAD_SAFARI_UA, "iPadOS / Safari");
        assertNewDeviceAlert(
            MAC_CHROME_UA,
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36 OPR/114.0.0.0",
            "macOS / Opera");
        assertNewDeviceAlert(ANDROID_PIXEL_UA, ANDROID_SAMSUNG_UA, "Android (SM-S918B) / Chrome");
    }

    @Test
    void disabledAlertSettingSkipsDetection() {
        LoginIdentitySetting disabled = LoginIdentitySetting.defaultSetting().toBuilder()
            .unusualLoginAlertEnabled(false)
            .build();
        when(settingValueService.getPlatformLoginIdentitySetting()).thenReturn(disabled);

        listener.onLoginSucceeded(new LoginSucceededEvent(
            100L, 7L, null, LoginDevice.WEB, "198.51.100.8", "中国|北京|北京|联通", WIN_EDGE_UA, LOGIN_TIME));

        verify(sessionRepository, never()).findRecentByUserId(any(), any(), any(), anyInt());
        verify(messageApi, never()).send(any());
    }

    @Test
    void detectsWeComBeforeWeChatAndAvoidsAxiosMatchingIosAndExtractsDetailedUaFeatures() {
        assertThat(SysLoginRiskAlertListener.DEDUP_KEY_PREFIX).startsWith(AuthRedisKeys.PREFIX);
        assertThat(SysLoginRiskAlertListener.extractUaFamily("Mozilla/5.0 AppleWebKit wxwork/4.1 MicroMessenger/8.0"))
            .isEqualTo("OtherOS / WeCom");
        assertThat(SysLoginRiskAlertListener.extractUaFamily("axios/1.7.2"))
            .isEqualTo("OtherOS / OtherClient");
        assertThat(SysLoginRiskAlertListener.extractUaFamily(IPHONE_SAFARI_UA))
            .isEqualTo("iOS / Safari");
        assertThat(SysLoginRiskAlertListener.extractUaFamily(IPAD_SAFARI_UA))
            .isEqualTo("iPadOS / Safari");
        assertThat(SysLoginRiskAlertListener.extractUaFamily(LINUX_CHROME_UA))
            .isEqualTo("Linux (x86_64) / Chrome");
        assertThat(SysLoginRiskAlertListener.extractUaFamily(
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"))
            .isEqualTo("Android / Chrome");
        assertThat(SysLoginRiskAlertListener.extractUaFamily(ANDROID_PIXEL_UA))
            .isEqualTo("Android (Pixel 8) / Chrome");

        assertThat(SysLoginRiskAlertListener.extractRegionKey("中国|浙江|杭州|电信")).isEqualTo("中国|浙江|杭州");
        assertThat(SysLoginRiskAlertListener.extractRegionKey("中国|浙江|杭州")).isEqualTo("中国|浙江|杭州");
        assertThat(SysLoginRiskAlertListener.extractRegionKey("中国|香港|电信")).isEqualTo("中国|香港");
        assertThat(SysLoginRiskAlertListener.extractRegionKey("新加坡|SingTel")).isEqualTo("新加坡");
    }

    @Test
    void sendFailureDeletesDedupKeySoNextAttemptCanRetry() {
        SysLoginSession previous = SysLoginSession.builder()
            .id(99L)
            .userId(7L)
            .loginDevice(LoginDevice.WEB.name())
            .clientRegion("中国|浙江|杭州|电信")
            .userAgent(MAC_CHROME_UA)
            .build();
        when(sessionRepository.findRecentByUserId(eq(7L), any(Instant.class), eq(100L), anyInt()))
            .thenReturn(List.of(previous));
        when(redisClient.setIfAbsent(anyString(), eq("1"), eq(Duration.ofMinutes(30)))).thenReturn(Boolean.TRUE);
        doThrow(new IllegalStateException("queue down")).when(messageApi).send(any());

        listener.onLoginSucceeded(new LoginSucceededEvent(
            100L, 7L, null, LoginDevice.WEB, "198.51.100.8", "中国|北京|北京|联通", MAC_CHROME_UA, LOGIN_TIME));

        verify(redisClient).delete(anyString());
    }

    private void assertNewDeviceAlert(String previousUa, String currentUa, String expectedSummary) {
        SysLoginSession previous = SysLoginSession.builder()
            .id(99L)
            .userId(7L)
            .loginDevice(LoginDevice.WEB.name())
            .clientRegion("中国|浙江|杭州|电信")
            .userAgent(previousUa)
            .build();
        when(sessionRepository.findRecentByUserId(eq(7L), any(Instant.class), eq(100L), anyInt()))
            .thenReturn(List.of(previous));
        when(redisClient.setIfAbsent(anyString(), eq("1"), eq(Duration.ofMinutes(30)))).thenReturn(Boolean.TRUE);

        listener.onLoginSucceeded(new LoginSucceededEvent(
            100L, 7L, null, LoginDevice.WEB, "203.0.113.10", "中国|浙江|杭州|电信", currentUa, LOGIN_TIME));

        ArgumentCaptor<MessageSendCommandDTO> captor = ArgumentCaptor.forClass(MessageSendCommandDTO.class);
        verify(messageApi).send(captor.capture());
        assertThat(captor.getValue().variables())
            .containsEntry("riskType", LoginRiskType.NEW_DEVICE)
            .containsEntry("deviceSummary", expectedSummary);
        org.mockito.Mockito.reset(messageApi, redisClient);
    }
}
