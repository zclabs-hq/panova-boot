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

package cn.zclabs.panova.bootstrap.i18n;

import cn.zclabs.panova.bootstrap.ModuleSources;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.infrastructure.security.satoken.SaTokenExceptionHandler;
import cn.zclabs.panova.infrastructure.web.mvc.GlobalExceptionHandler;
import org.apache.commons.lang3.StringUtils;
import tools.jackson.databind.json.JsonMapper;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.announcement.SysAnnouncementSaveDTO;
import cn.zclabs.panova.modules.system.application.dto.auth.SysAuthLoginDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserCreateDTO;
import jakarta.validation.ConstraintViolation;
import java.math.BigDecimal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginMessageBundleTest {

    /**
     * 提取消息资源文件中键名的匹配规则
     */
    private static final Pattern PROPERTY_KEY = Pattern.compile("^([^=#\\s][^=]*)=");

    /**
     * 匹配消息中的占位符标记，如 {@code {0}} 或 {@code {max}}
     */
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{[^{}]+}");

    /**
     * 测试使用的消息源，用于核对中文和英文资源
     */
    private MessageSource messageSource;

    @BeforeEach
    void setUpMessageSource() {
        ResourceBundleMessageSource resourceBundleMessageSource = new ResourceBundleMessageSource();
        resourceBundleMessageSource.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        resourceBundleMessageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        resourceBundleMessageSource.setFallbackToSystemLocale(false);
        messageSource = resourceBundleMessageSource;
        new I18nUtils(messageSource);
    }

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void missingResourceReturnsNotFound() {
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        ResponseEntity<R<Void>> response = newHandler()
            .handleMissingResource(new NoResourceFoundException(HttpMethod.GET, "/sys/missing", "No static resource"));

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        R<Void> body = Objects.requireNonNull(response.getBody());
        assertEquals(ResultCode.NOT_FOUND.getCode(), body.code());
        assertEquals("找不到相关内容，可能已被删除", body.message());
    }

    @Test
    void returnsLoginFailureMessageForRequestLocale() {
        GlobalExceptionHandler handler = newHandler();

        assertEquals("账号或密码错误", handleLoginFailure(handler, Locale.SIMPLIFIED_CHINESE).message());
        assertEquals("Incorrect account or password", handleLoginFailure(handler, Locale.US).message());
    }

    @Test
    void returnsMissingCredentialMessagesForRequestLocale() {
        GlobalExceptionHandler handler = newHandler();
        BizException missingPassword = BizException.i18n(ResultCode.PARAM_INVALID, "auth.login.password.required");
        BizException missingCode = BizException.i18n(ResultCode.PARAM_INVALID, "auth.login.code.required");

        assertEquals("请输入密码", handle(handler, missingPassword, Locale.SIMPLIFIED_CHINESE).message());
        assertEquals("Please enter your password", handle(handler, missingPassword, Locale.US).message());
        assertEquals("请输入 6 位数字验证码", handle(handler, missingCode, Locale.SIMPLIFIED_CHINESE).message());
        assertEquals("Enter the 6-digit verification code", handle(handler, missingCode, Locale.US).message());
    }

    @Test
    void returnsLoginValidationMessagesForRequestLocale() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.setValidationMessageSource(messageSource);
        validator.afterPropertiesSet();
        LocaleContextHolder.setLocale(Locale.US);

        // 密码只在账号密码登录时必填，由登录流程按登录方式检查，请求校验只要求账号并检查验证码格式
        SysAuthLoginDTO loginDTO = new SysAuthLoginDTO();
        loginDTO.setCode("12ab");
        Set<String> messages = validator.validate(loginDTO).stream()
            .map(ConstraintViolation::getMessage)
            .collect(Collectors.toSet());

        assertEquals(Set.of("Please enter your account", "Enter the 6-digit verification code"), messages);
        validator.close();
    }

    @Test
    void returnsUserCreateValidationMessagesForRequestLocale() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.setValidationMessageSource(messageSource);
        validator.afterPropertiesSet();
        LocaleContextHolder.setLocale(Locale.US);

        Set<String> messages = validator.validate(new SysUserCreateDTO()).stream()
            .map(ConstraintViolation::getMessage)
            .collect(Collectors.toSet());

        assertEquals(Set.of("Please enter an account", "Please enter a password"), messages);
        validator.close();
    }

    @Test
    void returnsParameterizedModuleValidationMessagesForRequestLocale() {
        try (LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean()) {
            validator.setValidationMessageSource(messageSource);
            validator.afterPropertiesSet();

            LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
            assertEquals(Set.of("备注不能超过 256 个字符"),
                violationMessages(validator.validateValue(SysFileStorageCreateDTO.class, "remark", "r".repeat(257))));
            assertEquals(Set.of("公告标题不能超过 200 个字符"),
                violationMessages(validator.validateValue(SysAnnouncementSaveDTO.class, "title", "t".repeat(201))));
            assertEquals(Set.of("请输入不小于 0 的金额"),
                violationMessages(validator.validateValue(SalesOrderCreateDTO.class, "amount", new BigDecimal("-1"))));
            assertEquals("请选择要查看的日志", messageSource.getMessage("log.query.id.required", null, Locale.SIMPLIFIED_CHINESE));

            LocaleContextHolder.setLocale(Locale.US);
            assertEquals(Set.of("Remark cannot exceed 256 characters"),
                violationMessages(validator.validateValue(SysFileStorageCreateDTO.class, "remark", "r".repeat(257))));
            assertEquals(Set.of("The title cannot exceed 200 characters"),
                violationMessages(validator.validateValue(SysAnnouncementSaveDTO.class, "title", "t".repeat(201))));
            assertEquals(Set.of("Please enter an amount no less than 0"),
                violationMessages(validator.validateValue(SalesOrderCreateDTO.class, "amount", new BigDecimal("-1"))));
            assertEquals("Select a log to view", messageSource.getMessage("log.query.id.required", null, Locale.US));
        }
    }

    private static Set<String> violationMessages(Set<? extends ConstraintViolation<?>> violations) {
        return violations.stream().map(ConstraintViolation::getMessage).collect(Collectors.toSet());
    }

    @Test
    void returnsTableFilterInvalidReasonMessageForRequestLocale() {
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        assertEquals("选项来源类型不受支持",
            I18nUtils.getMessage("system.table-filter.invalid-reason.option-source-type.unsupported"));
        LocaleContextHolder.setLocale(Locale.US);
        assertEquals("The option source type is not supported",
            I18nUtils.getMessage("system.table-filter.invalid-reason.option-source-type.unsupported"));
    }

    @Test
    void returnsDailyBusinessErrorWithoutResultCodeEntry() {
        GlobalExceptionHandler handler = newHandler();

        assertEquals("组织层级已被其他操作修改，请刷新后重试",
            handle(handler, BizException.i18n("system.org.hierarchy.concurrent-update"),
                Locale.SIMPLIFIED_CHINESE).message());
        assertEquals("Organization code ORG-001 already exists",
            handle(handler, BizException.i18n("system.org.code.already-exists", "ORG-001"), Locale.US).message());
    }

    @Test
    void returnsInternalErrorMessageForRequestLocale() throws Exception {
        GlobalExceptionHandler handler = newHandler();

        assertEquals("系统繁忙，请稍后重试", handleUnexpectedFailure(handler, Locale.SIMPLIFIED_CHINESE).message());
        assertEquals("The system is busy. Please try again later", handleUnexpectedFailure(handler, Locale.US).message());
    }

    @Test
    void returnsRequestParameterErrorForRequestLocale() {
        GlobalExceptionHandler handler = newHandler();
        LocaleContextHolder.setLocale(Locale.US);

        ResponseEntity<R<Void>> response = handler.handleMissingServletRequestParameterException(
            new MissingServletRequestParameterException("id", "Long"));

        assertEquals("Please check that all fields are complete and correct",
            Objects.requireNonNull(response.getBody()).message());
    }

    @Test
    void returnsSaTokenRejectionForRequestLocale() {
        SaTokenExceptionHandler handler = new SaTokenExceptionHandler(Mockito.mock(ExceptionLogRecorder.class));
        LocaleContextHolder.setLocale(Locale.US);

        R<Void> denied = Objects.requireNonNull(
            handler.handleSaTokenException(new NotPermissionException("sys:user:add")).getBody());

        assertEquals(ResultCode.API_PERMISSION_DENIED.getCode(), denied.code());
        assertEquals("You do not have permission to perform this action. Please contact an administrator",
            denied.message());
    }

    @Test
    void missingMessageKeyFallsBackToBadRequestForRequestLocale() {
        LocaleContextHolder.setLocale(Locale.US);
        String missingKey = String.join(".", "common", "missing-key-for-test");

        assertEquals("The submitted information is invalid. Check and try again",
            I18nUtils.getMessage(missingKey));
    }

    @Test
    void everyResultCodeHasMessageKeyPresentInBothBundles() throws Exception {
        List<String> zhKeys = readKeys("i18n/messages.properties");
        List<String> enKeys = readKeys("i18n/messages_en_US.properties");
        assertEquals(zhKeys, enKeys);
        assertEquals(zhKeys.size(), Set.copyOf(zhKeys).size());

        for (ResultCode resultCode : EnumSet.allOf(ResultCode.class)) {
            assertFalse(StringUtils.isBlank(resultCode.getMessageKey()),
                () -> resultCode.name() + " missing messageKey");
            assertTrue(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.messages(false).containsKey(resultCode.getMessageKey()),
                () -> resultCode.name() + " key absent from bundles: " + resultCode.getMessageKey());
        }
    }

    @Test
    void validationMessageBundlesHaveSameOrderedKeys() throws Exception {
        List<String> zhKeys = readKeys("ValidationMessages.properties");
        List<String> enKeys = readKeys("ValidationMessages_en_US.properties");
        assertFalse(zhKeys.isEmpty());
        assertEquals(zhKeys, enKeys);
        assertEquals(zhKeys.size(), Set.copyOf(zhKeys).size());
    }

    @Test
    void moduleMessageBundlesHaveSameOrderedKeysAndNoForbiddenVerbs() throws Exception {
        Pattern forbiddenVerb = Pattern.compile("(?i)\\b[A-Za-z0-9_$-]*re[s]olve[A-Za-z0-9_$-]*\\b");
        Map<String, String> zhAll = new HashMap<>();
        Map<String, String> enAll = new HashMap<>();
        Map<String, String> zhOwner = new HashMap<>();
        Map<String, String> enOwner = new HashMap<>();
        for (String coreBase : List.of("i18n/messages", "ValidationMessages")) {
            String zhResource = coreBase + ".properties";
            String enResource = coreBase + "_en_US.properties";
            try (var zhIn = LoginMessageBundleTest.class.getClassLoader().getResourceAsStream(zhResource);
                 var enIn = LoginMessageBundleTest.class.getClassLoader().getResourceAsStream(enResource)) {
                Objects.requireNonNull(zhIn, "missing classpath resource " + zhResource);
                Objects.requireNonNull(enIn, "missing classpath resource " + enResource);
                String zhText = new String(zhIn.readAllBytes(), StandardCharsets.UTF_8);
                String enText = new String(enIn.readAllBytes(), StandardCharsets.UTF_8);
                assertFalse(forbiddenVerb.matcher(zhText).find(), () -> zhResource + " contains forbidden English verb");
                assertFalse(forbiddenVerb.matcher(enText).find(), () -> enResource + " contains forbidden English verb");
                mergeBundle(zhResource, loadPropertiesText(zhText), zhAll, zhOwner);
                mergeBundle(enResource, loadPropertiesText(enText), enAll, enOwner);
            }
        }
        Path messagePath = Path.of("src", "main", "resources", "i18n", "messages.properties");
        Path validationPath = Path.of("src", "main", "resources", "ValidationMessages.properties");
        for (Path subRoot : ModuleSources.roots(Path.of("../panova-boot-infrastructure"))) {
            if (!Files.exists(subRoot)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(subRoot)) {
                List<Path> zhBundles = walk
                    .filter(Files::isRegularFile)
                    .filter(path -> path.endsWith(messagePath) || path.endsWith(validationPath))
                    .sorted()
                    .toList();
                for (Path zhBundle : zhBundles) {
                    String zhName = zhBundle.getFileName().toString();
                    Path enBundle = Path.of(zhBundle.getParent().toString(), zhName.replace(".properties", "_en_US.properties"));
                    assertTrue(Files.exists(enBundle), () -> "missing English bundle for " + zhBundle);
                    String zhText = Files.readString(zhBundle, StandardCharsets.UTF_8);
                    String enText = Files.readString(enBundle, StandardCharsets.UTF_8);
                    assertFalse(forbiddenVerb.matcher(zhText).find(), () -> zhBundle + " contains forbidden English verb");
                    assertFalse(forbiddenVerb.matcher(enText).find(), () -> enBundle + " contains forbidden English verb");
                    List<String> zhKeys = extractKeys(zhText);
                    List<String> enKeys = extractKeys(enText);
                    assertEquals(zhKeys, enKeys, () -> "zh/en key mismatch for " + zhBundle);
                    assertEquals(zhKeys.size(), Set.copyOf(zhKeys).size(), () -> "duplicate key in " + zhBundle);
                    assertEquals(enKeys.size(), Set.copyOf(enKeys).size(), () -> "duplicate key in " + enBundle);
                    mergeBundle(zhBundle.toString(), loadPropertiesText(zhText), zhAll, zhOwner);
                    mergeBundle(enBundle.toString(), loadPropertiesText(enText), enAll, enOwner);
                }
            }
        }
        assertEquals(zhAll.keySet(), enAll.keySet(), "zh/en global key sets differ");
        for (String key : zhAll.keySet()) {
            assertEquals(placeholders(zhAll.get(key)), placeholders(enAll.get(key)),
                () -> "placeholder mismatch for key " + key + " (" + zhOwner.get(key) + " vs " + enOwner.get(key) + ")");
        }
    }

    private static void mergeBundle(String source, Properties props, Map<String, String> target, Map<String, String> owners) {
        for (String key : props.stringPropertyNames()) {
            String previousOwner = owners.putIfAbsent(key, source);
            assertTrue(previousOwner == null,
                () -> "duplicate key " + key + " across " + previousOwner + " and " + source);
            target.put(key, props.getProperty(key));
        }
    }

    private static Properties loadPropertiesText(String text) throws Exception {
        Properties properties = new Properties();
        properties.load(new java.io.StringReader(text));
        return properties;
    }

    private static List<String> placeholders(String value) {
        List<String> found = new ArrayList<>();
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(value);
        while (matcher.find()) {
            found.add(matcher.group());
        }
        return found.stream().sorted().toList();
    }

    private static List<String> readKeys(String classpathResource) throws Exception {
        try (var input = LoginMessageBundleTest.class.getClassLoader().getResourceAsStream(classpathResource)) {
            Objects.requireNonNull(input, "missing classpath resource " + classpathResource);
            return extractKeys(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static List<String> extractKeys(String content) {
        List<String> keys = new ArrayList<>();
        for (String line : content.split("\n")) {
            Matcher matcher = PROPERTY_KEY.matcher(line.trim());
            if (matcher.find()) {
                keys.add(matcher.group(1));
            }
        }
        return keys;
    }

    private static GlobalExceptionHandler newHandler() {
        return new GlobalExceptionHandler(Mockito.mock(ExceptionLogRecorder.class),
            new ApiPayloadCapturer(new LogProperties(), JsonMapper.builder().build()));
    }

    private static R<Void> handleLoginFailure(GlobalExceptionHandler handler, Locale locale) {
        return handle(handler, BizException.of(ResultCode.LOGIN_FAILED), locale);
    }

    private static R<Void> handle(GlobalExceptionHandler handler, BizException exception, Locale locale) {
        LocaleContextHolder.setLocale(locale);
        ResponseEntity<R<Void>> response = handler.handleBizException(exception);
        return Objects.requireNonNull(response.getBody());
    }

    private static R<Void> handleUnexpectedFailure(GlobalExceptionHandler handler, Locale locale) throws Exception {
        LocaleContextHolder.setLocale(locale);
        ResponseEntity<R<Void>> response = handler.handleException(new IllegalStateException("invalid configuration"));
        return Objects.requireNonNull(response.getBody());
    }
}
