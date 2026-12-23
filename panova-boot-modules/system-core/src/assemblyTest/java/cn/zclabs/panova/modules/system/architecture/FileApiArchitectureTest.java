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

package cn.zclabs.panova.modules.system.architecture;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 文件 API 保持接口契约，不承担业务实现或文件系统访问
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
@ArchTag("archunit")
@AnalyzeClasses(packages = "cn.zclabs.panova.modules.system.api.file")
class FileApiArchitectureTest {

    /** 文件能力以接口提供，具体实现留在 core */
    @ArchTest
    static final ArchRule APIS_ARE_INTERFACES = classes()
        .that().haveSimpleNameEndingWith("Api")
        .should().beInterfaces();

    /** API 不依赖业务实现、Spring 装配或本地文件操作 */
    @ArchTest
    static final ArchRule API_HAS_NO_IMPLEMENTATION_DEPENDENCIES = noClasses()
        .should().dependOnClassesThat().resideInAnyPackage(
            "cn.zclabs.panova.modules.system.application..",
            "cn.zclabs.panova.modules.system.infrastructure..",
            "org.springframework..")
        .orShould().dependOnClassesThat().haveFullyQualifiedName("java.nio.file.Files");
}
