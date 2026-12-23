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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.BackgroundIdentity;
import cn.zclabs.panova.common.util.HashUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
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
import cn.zclabs.panova.modules.system.domain.repository.SysLoginSessionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAuthMessageSceneProvider;
import com.google.common.base.Splitter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 异步监听登录成功事件，结合近 30 天历史会话比对离线归属地与设备特征摘要
 * 首次登录不误报，同地同设备不报警，异地或新设备首次登录时发送安全预警并在 30 分钟内去重
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SysLoginRiskAlertListener {

    /**
     * 历史可信基线回看天数
     */
    static final Duration BASELINE_WINDOW = Duration.ofDays(30);

    /**
     * 每次基线比对最多读取的历史登录会话数
     */
    static final int BASELINE_LIMIT = 200;

    /**
     * 同账号、同归属地、同设备的告警去重窗口
     */
    static final Duration DEDUP_WINDOW = Duration.ofMinutes(30);

    /**
     * 登录异常预警去重键前缀，格式为 {@code panova:auth:login-unusual-alert:{userId}:{digest}}
     */
    static final String DEDUP_KEY_PREFIX = AuthRedisKeys.PREFIX + "login-unusual-alert:";

    /**
     * 精确匹配 iPad 设备关键词，区分平板与手机形态
     */
    private static final Pattern IPAD_UA_PATTERN = Pattern.compile("(?:^|[^a-z])ipad(?:[^a-z]|$)");

    /**
     * 精确匹配 iOS 设备关键词，避免命中 axios 等包含 ios 子串的客户端标识
     */
    private static final Pattern IOS_UA_PATTERN = Pattern.compile("(?:^|[^a-z])(?:iphone|ipod|ios)(?:[^a-z]|$)");

    /**
     * 提取 Windows NT 内核版本号，区分 Windows 10/11 与早期版本
     */
    private static final Pattern WINDOWS_NT_PATTERN = Pattern.compile("windows nt (\\d+\\.\\d+)");

    /**
     * 提取包含 Android 标识的 User-Agent 括号详情段
     */
    private static final Pattern ANDROID_PARENS_PATTERN = Pattern.compile("\\(([^)]*android[^)]*)\\)", Pattern.CASE_INSENSITIVE);

    /**
     * 剥离 Android 机型尾部附带的固件编译号
     */
    private static final Pattern ANDROID_BUILD_SUFFIX_PATTERN = Pattern.compile("\\s+build/\\S+$", Pattern.CASE_INSENSITIVE);

    /**
     * 跳过 Android User-Agent 中的语言地区段（如 {@code zh-cn}、{@code en-us}）
     */
    private static final Pattern LOCALE_SEGMENT_PATTERN = Pattern.compile("^[a-z]{2}(?:-[a-z]{2,4})?$", Pattern.CASE_INSENSITIVE);

    /**
     * 允许作为设备摘要展示的 Android 机型格式
     */
    private static final Pattern ANDROID_MODEL_PATTERN = Pattern.compile("^[A-Za-z0-9._ +-]{2,48}$");

    /**
     * Android User-Agent 中不属于设备型号的占位符与通用词
     */
    private static final Set<String> ANDROID_IGNORED_TOKENS = Set.of(
        "k", "u", "wv", "mobile", "tablet", "linux", "x86_64", "aarch64", "arm64");

    /**
     * Windows NT 内核版本号到系统家族展示名的映射
     */
    private static final Map<String, String> WINDOWS_VERSION_LABELS = Map.of(
        "10.0", "Windows 10/11",
        "6.3", "Windows 8.1",
        "6.2", "Windows 8",
        "6.1", "Windows 7");

    /**
     * 识别常见运营商或云厂商后缀，防止中间行政区缺失时把运营商误判为省市段
     */
    private static final Pattern ISP_SEGMENT_PATTERN = Pattern.compile(
        "(?i)(?:内网IP|局域网|教育网|科技网|宽带|专线|电信|联通|移动|铁通|广电|"
            + "阿里云|腾讯云|华为云|百度云|金山云|京东云|天翼云|移动云|联通云|青云|"
            + "china\\s*(?:telecom|unicom|mobile)|ucloud|cloudflare|akamai|amazon|aws|google|microsoft|azure|oracle|"
            + "digitalocean|linode|vultr|singtel|starhub|kddi|softbank|ntt|pccw|hkt|cht|isp)$");

    /**
     * 后台执行身份使用的任务名称
     */
    private static final String JOB_NAME = "login-risk-alert";

    /**
     * 归属地比较保留的行政区层级数（国家、省份、城市），忽略运营商差异
     */
    private static final int REGION_KEY_SEGMENTS = 3;

    /**
     * 按竖线拆分归属地展示文本
     */
    private static final Splitter PIPE_SPLITTER = Splitter.on(Chars.PIPE).trimResults().omitEmptyStrings();

    /**
     * 按分号拆分 User-Agent 括号内的字段列表
     */
    private static final Splitter SEMICOLON_SPLITTER = Splitter.on(Chars.SEMICOLON).trimResults().omitEmptyStrings();

    private final RedisClient redisClient;

    private final SysLoginSessionRepository sysLoginSessionRepository;
    private final SysTenantRepository sysTenantRepository;

    private final SysSettingValueService sysSettingValueService;
    private final SysMessageSceneService sysMessageSceneService;

    private final SysMessageApi sysMessageApi;

    /**
     * 异步响应登录成功事件；检测或发送异常仅记录告警日志，不干扰正常登录流程
     *
     * @param event 登录成功事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Async
    @EventListener
    public void onLoginSucceeded(LoginSucceededEvent event) {
        if (event == null || event.userId() == null) {
            return;
        }
        try {
            BackgroundIdentity.runInWorkspace(JOB_NAME, event.tenantId(), () -> detectAndAlert(event));
        } catch (RuntimeException ex) {
            log.warn("登录风险检测执行失败: userId={}, sessionId={}, errorType={}",
                event.userId(), event.sessionId(), ex.getClass().getSimpleName(), ex);
        }
    }

    /**
     * 在目标工作区上下文中比对历史基线并在命中异常登录时发送预警消息
     *
     * @param event 登录成功事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    void detectAndAlert(LoginSucceededEvent event) {
        // 1. 平台开关关闭或安全场景已停用时直接跳过
        if (BooleanUtils.isNotTrue(sysSettingValueService.getPlatformLoginIdentitySetting().unusualLoginAlertEnabled())) {
            return;
        }
        if (!sysMessageSceneService.getRuntimeScene(SysAuthMessageSceneProvider.LOGIN_UNUSUAL.code()).enabled()) {
            return;
        }

        // 2. 读取近 30 天历史成功会话，无历史记录视为首次登录不误报
        Instant loginTime = Objects.requireNonNullElseGet(event.loginTime(), Instant::now);
        List<SysLoginSession> history = sysLoginSessionRepository.findRecentByUserId(
            event.userId(), loginTime.minus(BASELINE_WINDOW), event.sessionId(), BASELINE_LIMIT);
        if (ObjectUtils.isEmpty(history)) {
            return;
        }

        // 3. 比对省市归属地与设备特征摘要
        String currentRegionKey = extractRegionKey(event.clientRegion());
        String currentUaFamily = extractUaFamily(event.userAgent());
        LoginDevice device = Objects.requireNonNullElse(event.loginDevice(), LoginDevice.WEB);
        String currentDeviceDigest = buildDeviceDigest(device.name(), currentUaFamily);

        Set<String> knownRegions = history.stream()
            .map(previous -> extractRegionKey(previous.getClientRegion()))
            .filter(StringUtils::isNotBlank)
            .collect(Collectors.toSet());
        Set<String> knownDevices = history.stream()
            .map(previous -> buildDeviceDigest(
                StringUtils.defaultIfBlank(previous.getLoginDevice(), LoginDevice.WEB.name()),
                extractUaFamily(previous.getUserAgent())))
            .collect(Collectors.toSet());

        boolean unusualRegion = StringUtils.isNotBlank(currentRegionKey)
            && !knownRegions.isEmpty()
            && !knownRegions.contains(currentRegionKey);
        boolean unusualDevice = !knownDevices.contains(currentDeviceDigest);
        if (!unusualRegion && !unusualDevice) {
            return;
        }

        // 4. 同账号、同归属地、同设备在 30 分钟内仅触发一次提醒
        String dedupDigest = HashUtils.sha256Hex(currentRegionKey + Chars.PIPE + currentDeviceDigest);
        String dedupKey = DEDUP_KEY_PREFIX + event.userId() + Chars.COLON + dedupDigest;
        if (BooleanUtils.isNotTrue(redisClient.setIfAbsent(dedupKey, Chars.ONE, DEDUP_WINDOW))) {
            return;
        }

        // 5. 组装并发送安全预警消息至本人，发送失败时回滚去重键以免丢失首次预警
        LoginRiskType riskType = LoginRiskType.of(unusualRegion, unusualDevice);
        try {
            MessageSendCommandDTO command = MessageSendCommandDTO.of(SysAuthMessageSceneProvider.LOGIN_UNUSUAL)
                .bizKey("login-unusual:%d:%d".formatted(event.userId(), loginTime.toEpochMilli()))
                .variable("loginTime", loginTime)
                .variable("clientIp", StringUtils.defaultIfBlank(event.clientIp(), Chars.PLACEHOLDER))
                .variable("clientRegion", StringUtils.defaultIfBlank(event.clientRegion(), Chars.PLACEHOLDER))
                .variable("loginDevice", device.name())
                .variable("deviceSummary", currentUaFamily)
                .variable("workspaceName", findWorkspaceName(event.tenantId()))
                .variable("riskType", riskType)
                .user(event.userId());
            sysMessageApi.send(command);
            log.info("已触发异常登录预警: userId={}, tenantId={}, riskType={}, region={}",
                event.userId(), event.tenantId(), riskType, currentRegionKey);
        } catch (RuntimeException ex) {
            deleteDedupKeySafely(dedupKey);
            throw ex;
        }
    }

    /**
     * 发送预警异常时回滚去重键，避免清理异常掩盖原始发送异常
     *
     * @param dedupKey 去重键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private void deleteDedupKeySafely(String dedupKey) {
        try {
            redisClient.delete(dedupKey);
        } catch (RuntimeException cleanupEx) {
            log.warn("清理异常登录预警去重键失败: dedupKey={}", dedupKey, cleanupEx);
        }
    }

    /**
     * 提取用于基线比对的归属地键：完整四段时保留国家、省份、城市三段；
     * 若因中间省市缺失导致展示文本不足四段，则剔除末尾的运营商段，避免切换宽带或移动网络误报
     *
     * @param clientRegion 归属地原始展示文本，如 {@code 中国|浙江|杭州|电信}
     * @return {@link String} 归属地比较键；空白时返回空串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    static String extractRegionKey(String clientRegion) {
        if (StringUtils.isBlank(clientRegion)) {
            return Chars.EMPTY;
        }
        List<String> parts = PIPE_SPLITTER.splitToList(clientRegion);
        if (parts.isEmpty()) {
            return Chars.EMPTY;
        }
        if (parts.size() > REGION_KEY_SEGMENTS) {
            return String.join(Chars.PIPE, parts.subList(0, REGION_KEY_SEGMENTS));
        }
        if (parts.size() >= 2 && ISP_SEGMENT_PATTERN.matcher(parts.getLast()).find()) {
            return String.join(Chars.PIPE, parts.subList(0, parts.size() - 1));
        }
        return String.join(Chars.PIPE, parts);
    }

    /**
     * 从 User-Agent 提取操作系统和客户端类型，保留可识别的架构或机型，忽略浏览器小版本变化
     *
     * @param userAgent 原始 User-Agent，允许为空
     * @return {@link String} 稳定的设备特征摘要，如 {@code macOS / Chrome}、{@code Windows 10/11 (x64) / Edge}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    static String extractUaFamily(String userAgent) {
        if (StringUtils.isBlank(userAgent)) {
            return "Unknown";
        }
        String lower = userAgent.toLowerCase(Locale.ROOT);
        String os = detectOsFamily(userAgent, lower);
        String client = detectClientFamily(lower);
        return "%s / %s".formatted(os, client);
    }

    /**
     * 计算设备特征摘要，组合登录端类型与 UA 家族并取 SHA-256
     *
     * @param loginDevice 登录端类型
     * @param uaFamily    UA 家族标识
     * @return {@link String} 十六进制 SHA-256 摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    static String buildDeviceDigest(String loginDevice, String uaFamily) {
        return HashUtils.sha256Hex(StringUtils.defaultString(loginDevice) + Chars.PIPE + StringUtils.defaultString(uaFamily));
    }

    /**
     * 识别操作系统，并尽量区分设备类型、架构或机型
     *
     * @param raw   原始 User-Agent
     * @param lower 小写 User-Agent
     * @return {@link String} 操作系统特征名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String detectOsFamily(String raw, String lower) {
        if (IPAD_UA_PATTERN.matcher(lower).find()) {
            return "iPadOS";
        }
        if (IOS_UA_PATTERN.matcher(lower).find()) {
            return "iOS";
        }
        if (lower.contains("harmonyos")) {
            return "HarmonyOS";
        }
        if (lower.contains("android")) {
            return detectAndroidFamily(raw);
        }
        if (lower.contains("windows")) {
            return detectWindowsFamily(lower);
        }
        if (lower.contains("mac os") || lower.contains("macintosh")) {
            return "macOS";
        }
        if (lower.contains("linux")) {
            return detectLinuxFamily(lower);
        }
        return "OtherOS";
    }

    /**
     * 识别 Android 设备，浏览器未隐藏机型时将型号加入摘要
     *
     * @param raw 原始 User-Agent
     * @return {@link String} {@code Android} 或 {@code Android (<model>)}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    private static String detectAndroidFamily(String raw) {
        Matcher parensMatcher = ANDROID_PARENS_PATTERN.matcher(raw);
        if (!parensMatcher.find()) {
            return "Android";
        }
        List<String> parts = SEMICOLON_SPLITTER.splitToList(parensMatcher.group(1));
        int androidIndex = -1;
        for (int i = 0; i < parts.size(); i++) {
            String segmentLower = parts.get(i).toLowerCase(Locale.ROOT);
            if ("android".equals(segmentLower) || segmentLower.startsWith("android ")) {
                androidIndex = i;
                break;
            }
        }
        if (androidIndex < 0) {
            return "Android";
        }
        for (int i = androidIndex + 1; i < parts.size(); i++) {
            String candidate = ANDROID_BUILD_SUFFIX_PATTERN.matcher(parts.get(i)).replaceFirst(Chars.EMPTY).trim();
            if (candidate.isEmpty() || ANDROID_IGNORED_TOKENS.contains(candidate.toLowerCase(Locale.ROOT))) {
                continue;
            }
            if (LOCALE_SEGMENT_PATTERN.matcher(candidate).matches()) {
                continue;
            }
            if (ANDROID_MODEL_PATTERN.matcher(candidate).matches()) {
                return "Android (%s)".formatted(candidate);
            }
        }
        return "Android";
    }

    /**
     * 提取 Windows 大版本（如 10/11、7/8）与 CPU 架构（x64 / ARM64）
     *
     * @param lower 小写 User-Agent
     * @return {@link String} Windows 特征摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    private static String detectWindowsFamily(String lower) {
        Matcher ntMatcher = WINDOWS_NT_PATTERN.matcher(lower);
        String base = ntMatcher.find()
            ? WINDOWS_VERSION_LABELS.getOrDefault(ntMatcher.group(1), "Windows")
            : "Windows";
        String arch = "";
        if (lower.contains("arm64") || lower.contains("aarch64")) {
            arch = "ARM64";
        } else if (lower.contains("win64") || lower.contains("x64") || lower.contains("wow64")
            || lower.contains("x86_64") || lower.contains("amd64")) {
            arch = "x64";
        }
        return arch.isEmpty() ? base : "%s (%s)".formatted(base, arch);
    }

    /**
     * 提取 Linux 设备的 CPU 架构特征
     *
     * @param lower 小写 User-Agent
     * @return {@link String} Linux 特征摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    private static String detectLinuxFamily(String lower) {
        if (lower.contains("aarch64") || lower.contains("arm64")) {
            return "Linux (ARM64)";
        }
        if (lower.contains("x86_64") || lower.contains("amd64")) {
            return "Linux (x86_64)";
        }
        return "Linux";
    }

    /**
     * 识别浏览器或客户端宿主家族
     *
     * @param lower 小写 User-Agent
     * @return {@link String} 客户端家族名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String detectClientFamily(String lower) {
        if (lower.contains("wxwork")) {
            return "WeCom";
        }
        if (lower.contains("micromessenger")) {
            return "WeChat";
        }
        if (lower.contains("dingtalk")) {
            return "DingTalk";
        }
        if (lower.contains("lark") || lower.contains("feishu")) {
            return "Feishu";
        }
        if (lower.contains("edg/") || lower.contains("edge/")
            || lower.contains("edga/") || lower.contains("edgios/")) {
            return "Edge";
        }
        if (lower.contains("opr/") || lower.contains("opera")) {
            return "Opera";
        }
        if (lower.contains("firefox/") || lower.contains("fxios/")) {
            return "Firefox";
        }
        if (lower.contains("chrome/") || lower.contains("crios/")) {
            return "Chrome";
        }
        if (lower.contains("safari/")) {
            return "Safari";
        }
        return "OtherClient";
    }

    /**
     * 查询登录工作区的展示名称；平台后台返回本地化平台名称，租户工作区返回租户名称
     *
     * @param tenantId 工作区租户 ID，平台后台为 {@code null}
     * @return {@link String} 工作区展示名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private String findWorkspaceName(Long tenantId) {
        if (tenantId == null) {
            return I18nUtils.getMessage("security.login.unusual.workspace.platform");
        }
        SysTenant tenant = sysTenantRepository.findById(tenantId);
        return tenant == null || StringUtils.isBlank(tenant.getName()) ? String.valueOf(tenantId) : tenant.getName();
    }
}
