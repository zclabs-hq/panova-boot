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

package cn.zclabs.panova.modules.system.infrastructure.startup;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.plugins.job.scheduler.bridge.spi.JobMessageSceneProvider;
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneProvider;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageTemplateAssemblerImpl;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.model.MessageRenderContext;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageTemplateRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateContent;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageSceneRegistry;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageTemplateGuard;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageTemplateRenderer;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageVariableFormatter;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAlarmMessageSceneProvider;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAuthMessageSceneProvider;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysTenantMessageSceneProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.context.support.StaticMessageSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;

/**
 * 预置模板由迁移脚本写入：启动时每个使用模板的场景都要找到预置模板，且只用到场景声明的变量；
 * 共用一份预置模板的场景按各自的变量分别核对
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@ExtendWith(MockitoExtension.class)
class MessagePresetTemplateCheckerTest {

    /** 各业务模块的消息场景，与应用装配时一致 */
    static final List<MessageSceneProvider> PROVIDERS = List.of(new SysNoticeMessageSceneProvider(),
        new SysAuthMessageSceneProvider(), new SysAlarmMessageSceneProvider(), new SysTenantMessageSceneProvider(),
        new JobMessageSceneProvider());

    /** 写入预置模板的迁移脚本 */
    static final List<String> MIGRATIONS = List.of(
        "/db/migration/V1.0.0_2__seed_data.sql",
        "/db/module-migration/job_bridge/V1.0.0_1__seed_job_bridge_data.sql");

    /** 迁移脚本中的一行预置模板：编码、名称、已选语言、默认语言、内容 */
    private static final Pattern PRESET_ROW = Pattern.compile(
        "\\(\\d+::BIGINT, '([^']+)', '([^']+)', '(\\[[^']*])'::jsonb, '([^']+)',\\s*'((?:[^']|'')*)'::jsonb\\)");

    /** 迁移脚本写入的预置模板 */
    private static List<SysMessageTemplate> presets;

    /** i18n 资源，未登记的键按原键返回 */
    private final StaticMessageSource messageSource = new StaticMessageSource();

    @Mock
    private SysMessageTemplateRepository sysMessageTemplateRepository;

    /** 模板保存规则校验 */
    private MessageTemplateGuard guard;

    @BeforeAll
    static void readPresets() throws IOException {
        presets = readMigrationPresets(MIGRATIONS);
        assertEquals(14, presets.size(), "基础模块的预置模板数");
    }

    @BeforeEach
    void setUp() {
        messageSource.setUseCodeAsDefaultMessage(true);
        new I18nUtils(messageSource);
        guard = new MessageTemplateGuard(messageSource);
        lenient().when(sysMessageTemplateRepository.findVisibleByCodes(isNull(), any())).thenAnswer(invocation -> {
            Collection<String> codes = invocation.getArgument(1);
            return presets.stream().filter(template -> codes.contains(template.getCode())).toList();
        });
    }

    @Test
    void migrationSeedsAPresetForEveryTemplateScene() {
        MessagePresetTemplateChecker checker = checker(PROVIDERS);

        assertDoesNotThrow(() -> checker.run(new DefaultApplicationArguments()));
        SysMessageTemplate remind = preset("system.announcement.remind");
        assertEquals("message.scene.system.announcement.remind", remind.getName());
        assertEquals(List.of("zh-CN", "en-US"), remind.getLocales());
        assertEquals("zh-CN", remind.getDefaultLocale());
        assertTrue(remind.getContents().containsKey(MessageChannel.IN_APP));
        assertTrue(presets.stream().noneMatch(template -> template.getCode().equals("system.manual")));
        SysMessageTemplate alarm = preset("system.exception.alarm");
        assertTrue(alarm.getContents().containsKey(MessageChannel.IN_APP));
        assertTrue(alarm.getContents().containsKey(MessageChannel.EMAIL));
    }

    @Test
    void sceneWithoutPresetStopsStartup() {
        MessageSceneDefinition orphan = MessageSceneDefinition.builder("test.no.template").nameKey("test")
            .category(MessageCategory.BUSINESS).defaultChannels(MessageChannel.IN_APP).build();
        List<MessageSceneProvider> providers = new ArrayList<>(PROVIDERS);
        providers.add(() -> List.of(orphan));

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> checker(providers).run(new DefaultApplicationArguments()));

        assertTrue(ex.getMessage().contains("test.no.template(test.no.template)"), ex.getMessage());
    }

    @Test
    void missingExtraPresetStopsStartup() {
        MessageSceneDefinition extra = MessageSceneDefinition.builder("test.extra.template").nameKey("test")
            .category(MessageCategory.SYSTEM)
            .variable("title", MessageVariableType.STRING, 200, "通知")
            .variable("announcementNo", MessageVariableType.STRING, 64, "12")
            .variable("publishDeptName", MessageVariableType.STRING, 100, "行政部")
            .action("Announcement", "announcementId")
            .defaultChannels(MessageChannel.IN_APP)
            .defaultTemplate("system.announcement.remind")
            .extraPresetTemplates("test.extra.missing")
            .build();
        List<MessageSceneProvider> providers = new ArrayList<>(PROVIDERS);
        providers.add(() -> List.of(extra));

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> checker(providers).run(new DefaultApplicationArguments()));

        assertTrue(ex.getMessage().contains("test.extra.template(test.extra.missing)"), ex.getMessage());
    }

    @Test
    void sharedPresetIsCheckedAgainstEverySceneUsingIt() {
        MessageSceneDefinition copy = MessageSceneDefinition.builder("test.announcement.copy").nameKey("test")
            .category(MessageCategory.SYSTEM)
            .variable("title", MessageVariableType.STRING, 200, "通知")
            .variable("announcementNo", MessageVariableType.STRING, 64, "12")
            .variable("publishDeptName", MessageVariableType.STRING, 100, "行政部")
            .action("Announcement", "announcementId")
            .defaultChannels(MessageChannel.IN_APP)
            .defaultTemplate("system.announcement.remind")
            .build();
        MessageSceneDefinition lacking = MessageSceneDefinition.builder("test.announcement.lacking").nameKey("test")
            .category(MessageCategory.SYSTEM)
            .variable("title", MessageVariableType.STRING, 200, "通知")
            .defaultChannels(MessageChannel.IN_APP)
            .defaultTemplate("system.announcement.remind")
            .build();
        List<MessageSceneProvider> withCopy = new ArrayList<>(PROVIDERS);
        withCopy.add(() -> List.of(copy));
        List<MessageSceneProvider> withLacking = new ArrayList<>(PROVIDERS);
        withLacking.add(() -> List.of(lacking));

        assertDoesNotThrow(() -> checker(withCopy).run(new DefaultApplicationArguments()));
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> checker(withLacking).run(new DefaultApplicationArguments()));

        assertTrue(ex.getMessage().contains("test.announcement.lacking"), ex.getMessage());
        assertTrue(ex.getMessage().contains("system.announcement.remind"), ex.getMessage());
    }

    @Test
    void announcementPresetShowsSummaryOrSignInHint() {
        SysMessageTemplate template = preset("system.announcement.publish");
        MessageTemplateContent zh = template.content(MessageChannel.EMAIL, "zh-CN");
        MessageTemplateContent en = template.content(MessageChannel.IN_APP, "en-US");
        MessageTemplateRenderer renderer = new MessageTemplateRenderer(messageSource,
            new MessageVariableFormatter(messageSource));
        Map<String, Object> values = new HashMap<>();
        values.put("title", "放假通知");
        values.put("announcementNo", "12");
        values.put("publishDeptName", "行政部");
        values.put("summary", "共 7 天 <b>");

        String withSummary = renderer.renderHtml(zh.body(), context(values, Locale.SIMPLIFIED_CHINESE));
        assertTrue(withSummary.contains("<p>共 7 天 &lt;b&gt;</p>"), withSummary);
        assertFalse(withSummary.contains("请登录系统查看公告全文"));

        values.put("summary", "");
        String withoutSummary = renderer.renderHtml(zh.body(), context(values, Locale.SIMPLIFIED_CHINESE));
        assertTrue(withoutSummary.contains("<p>请登录系统查看公告全文。</p>"), withoutSummary);
        assertEquals("<p>行政部</p><p></p>", renderer.renderHtml("<p>{{publishDeptName}}</p><p>{{summary}}</p>",
            context(values, Locale.SIMPLIFIED_CHINESE)));
        assertTrue(renderer.renderHtml(en.body(), context(values, Locale.US))
            .endsWith("<p>Sign in to read the full announcement.</p>"));
    }

    private MessagePresetTemplateChecker checker(List<MessageSceneProvider> providers) {
        return new MessagePresetTemplateChecker(new MessageSceneRegistry(providers, List.of()),
            sysMessageTemplateRepository, guard);
    }

    private static SysMessageTemplate preset(String code) {
        return presets.stream().filter(template -> template.getCode().equals(code)).findFirst().orElseThrow();
    }

    private static MessageRenderContext context(Map<String, Object> values, Locale locale) {
        return new MessageRenderContext(SysNoticeMessageSceneProvider.ANNOUNCEMENT_PUBLISH, values, locale,
            ZoneId.of("Asia/Shanghai"));
    }

    /**
     * 按迁移脚本的写法读出预置模板；内容按库中 JSON 的读取方式转换，与运行时一致
     *
     * @param migrations 装配的种子脚本
     * @return {@link List} 预置模板
     * @throws IOException 读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    static List<SysMessageTemplate> readMigrationPresets(List<String> migrations) throws IOException {
        StringBuilder sql = new StringBuilder();
        for (String migration : migrations) {
            try (var stream = Objects.requireNonNull(MessagePresetTemplateCheckerTest.class.getResourceAsStream(migration))) {
                sql.append(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        SysMessageTemplateAssemblerImpl assembler = new SysMessageTemplateAssemblerImpl();
        List<SysMessageTemplate> templates = new ArrayList<>();
        Matcher matcher = PRESET_ROW.matcher(sql);
        while (matcher.find()) {
            SysMessageTemplate template = new SysMessageTemplate();
            template.setCode(matcher.group(1));
            template.setName(matcher.group(2));
            template.setLocales(assembler.localesFromJson(matcher.group(3)));
            template.setDefaultLocale(matcher.group(4));
            template.setContents(assembler.contentsFromJson(matcher.group(5).replace("''", "'")));
            templates.add(template);
        }
        return templates;
    }
}
