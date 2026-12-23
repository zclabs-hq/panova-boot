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

import cn.zclabs.panova.infrastructure.cache.RedisScripts;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 校验 Redis 的访问入口：只有 cache 包直接使用 RedisTemplate，Lua 脚本只在 {@link RedisScripts} 中创建
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
@ArchTag("archunit")
@AnalyzeClasses(packages = "cn.zclabs.panova", importOptions = ImportOption.DoNotIncludeTests.class)
class RedisAccessArchitectureTest {

    /** 读写经 RedisClient，发布订阅经 RedisTopicManager，其他类不直接注入 RedisTemplate */
    @ArchTest
    static final ArchRule REDIS_TEMPLATE_ONLY_IN_CACHE = noClasses()
        .that().resideOutsideOfPackage("cn.zclabs.panova.infrastructure.cache..")
        .should().dependOnClassesThat().areAssignableTo(RedisTemplate.class);

    /** Lua 脚本集中声明在 RedisScripts，其他类不新建脚本对象，只引用其中的常量 */
    @ArchTest
    static final ArchRule LUA_SCRIPTS_ONLY_IN_REDIS_SCRIPTS = noClasses()
        .that().doNotHaveFullyQualifiedName(RedisScripts.class.getName())
        .should().dependOnClassesThat().areAssignableTo(DefaultRedisScript.class)
        .orShould().callMethodWhere(new DescribedPredicate<>("RedisScript.of") {
            @Override
            public boolean test(JavaMethodCall call) {
                return call.getTargetOwner().isEquivalentTo(RedisScript.class) && "of".equals(call.getName());
            }
        });
}
