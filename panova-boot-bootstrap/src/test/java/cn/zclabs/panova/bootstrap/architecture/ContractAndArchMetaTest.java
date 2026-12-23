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

package cn.zclabs.panova.bootstrap.architecture;

import cn.zclabs.panova.infrastructure.i18n.TestMessageBundles;
import cn.zclabs.panova.modules.system.api.exports.spi.ExportColumn;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import org.apache.commons.lang3.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedWildcardType;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 校验架构测试标签完整性、审批事项契约元数据与导出列多语言键存在性
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@ArchTag("archunit")
@AnalyzeClasses(packages = "cn.zclabs.panova", importOptions = ImportOption.DoNotIncludeTests.class)
class ContractAndArchMetaTest {

    @ArchTest
    static void allArchitectureTestsDeclareArchTag(JavaClasses ignored) throws IOException {
        Path testRoot = Path.of("src/test/java");
        List<String> missingTag = new java.util.ArrayList<>();
        try (Stream<Path> walk = Files.walk(testRoot)) {
            List<Path> archFiles = walk
                .filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().endsWith("ArchitectureTest.java"))
                .sorted()
                .toList();
            for (Path archFile : archFiles) {
                String content = Files.readString(archFile, StandardCharsets.UTF_8);
                if (!content.contains("@ArchTag(\"archunit\")")) {
                    missingTag.add(archFile.toString());
                }
            }
        }
        assertThat(missingTag).isEmpty();
    }

    @ArchTest
    static void exportColumnLabelsExistInBundles(JavaClasses classes) throws IOException {
        Set<String> zhKeys = TestMessageBundles.businessMessages(false).stringPropertyNames();
        Set<String> enKeys = TestMessageBundles.businessMessages(true).stringPropertyNames();
        for (JavaClass javaClass : classes) {
            for (JavaField field : javaClass.getFields()) {
                field.tryGetAnnotationOfType(ExportColumn.class).ifPresent(ann ->
                    checkExportColumnLabel(ann.label(), javaClass.getSimpleName() + "." + field.getName(), zhKeys, enKeys)
                );
            }
            for (JavaMethod method : javaClass.getMethods()) {
                method.tryGetAnnotationOfType(ExportColumn.class).ifPresent(ann ->
                    checkExportColumnLabel(ann.label(), javaClass.getSimpleName() + "#" + method.getName(), zhKeys, enKeys)
                );
            }
        }
    }

    private static void checkExportColumnLabel(String label, String owner, Set<String> zhKeys, Set<String> enKeys) {
        if (StringUtils.isBlank(label)) {
            return;
        }
        assertThat(zhKeys).as("@ExportColumn on %s zh label", owner).contains(label);
        assertThat(enKeys).as("@ExportColumn on %s en label", owner).contains(label);
    }

    @ArchTest
    static void controllersWithParameterConstraintsDeclareValidated(JavaClasses classes) {
        List<String> violations = new java.util.ArrayList<>();
        for (JavaClass javaClass : classes) {
            if (!javaClass.isAnnotatedWith(RestController.class)) {
                continue;
            }
            Class<?> rawClass = javaClass.reflect();
            if (rawClass.isAnnotationPresent(Validated.class)) {
                continue;
            }
            for (Method method : rawClass.getDeclaredMethods()) {
                boolean hasConstraint = hasJakartaConstraint(method.getParameterAnnotations());
                if (!hasConstraint) {
                    for (AnnotatedType annotatedType : method.getAnnotatedParameterTypes()) {
                        if (hasJakartaConstraintType(annotatedType)) {
                            hasConstraint = true;
                            break;
                        }
                    }
                }
                if (hasConstraint) {
                    violations.add("%s#%s 参数或泛型元素含校验注解但控制器类未标注 @Validated"
                        .formatted(rawClass.getName(), method.getName()));
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    private static boolean hasJakartaConstraint(Annotation[][] parameterAnnotations) {
        for (Annotation[] paramAnns : parameterAnnotations) {
            for (Annotation ann : paramAnns) {
                if (isJakartaConstraint(ann)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasJakartaConstraintType(AnnotatedType type) {
        if (type == null) {
            return false;
        }
        for (Annotation ann : type.getAnnotations()) {
            if (isJakartaConstraint(ann)) {
                return true;
            }
        }
        if (type instanceof AnnotatedParameterizedType parameterized) {
            for (AnnotatedType arg : parameterized.getAnnotatedActualTypeArguments()) {
                if (hasJakartaConstraintType(arg)) {
                    return true;
                }
            }
        } else if (type instanceof AnnotatedArrayType arrayType) {
            return hasJakartaConstraintType(arrayType.getAnnotatedGenericComponentType());
        } else if (type instanceof AnnotatedWildcardType wildcard) {
            for (AnnotatedType bound : wildcard.getAnnotatedUpperBounds()) {
                if (hasJakartaConstraintType(bound)) {
                    return true;
                }
            }
            for (AnnotatedType bound : wildcard.getAnnotatedLowerBounds()) {
                if (hasJakartaConstraintType(bound)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isJakartaConstraint(Annotation ann) {
        return ann.annotationType().getPackageName().equals("jakarta.validation.constraints");
    }
}
