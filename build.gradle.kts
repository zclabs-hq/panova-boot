import com.diffplug.gradle.spotless.SpotlessExtension
import io.spring.gradle.dependencymanagement.dsl.DependencyManagementExtension
import org.gradle.api.file.RelativePath
import org.gradle.api.tasks.javadoc.Javadoc
import org.gradle.external.javadoc.StandardJavadocDocletOptions
import org.gradle.language.jvm.tasks.ProcessResources
import org.springframework.boot.gradle.plugin.SpringBootPlugin

// 根工程：统一仓库、插件、Java 版本、代码格式与规范检查；不写业务代码
plugins {
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.spring.dependency.management) apply false
    alias(libs.plugins.spotless) apply false
    alias(libs.plugins.ben.manes.versions)
}

group = "cn.zclabs.panova"
version = "1.0.0-alpha.2"

tasks.withType<com.github.benmanes.gradle.versions.updates.DependencyUpdatesTask> {
    rejectVersionIf {
        listOf("alpha", "beta", "rc", "cr", "m", "preview")
            .any { candidate.version.lowercase().contains(it) }
    }
}

allprojects {
    group = rootProject.group
    version = rootProject.version

    repositories {
        // mavenCentral 优先，保证构建可复现；mavenLocal 仅作本地调试快照的回退来源
        mavenCentral()
        mavenLocal()
    }
}

val bcprovVersion = libs.versions.bcprov.jdk18on.get()
val commonsCodecVersion = libs.versions.commons.codec.get()

subprojects {
    // 导入 Spring Boot BOM，统一约束子模块传递依赖版本
    pluginManager.apply("io.spring.dependency-management")

    extensions.configure<DependencyManagementExtension> {
        imports {
            mavenBom(SpringBootPlugin.BOM_COORDINATES)
        }
        dependencies {
            // 覆盖 Spring Boot BOM 的 1.22.1，修复 CVE-2026-119078 并与 docx4j 要求的版本对齐
            dependency("commons-codec:commons-codec:$commonsCodecVersion")
            // 覆盖 aliyun-dysmsapi 传递的 1.78.1，修复 CVE-2026-5598 等高危漏洞
            dependency("org.bouncycastle:bcprov-jdk18on:$bcprovVersion")
        }
    }

    pluginManager.withPlugin("java") {
        pluginManager.apply("com.diffplug.spotless")
        pluginManager.apply("checkstyle")
        pluginManager.apply("idea")
        pluginManager.apply("verify-no-direct-hutool")
        pluginManager.apply("verify-module-conventions")

        // Toolchain：libs.versions.toml → java
        configure<JavaPluginExtension> {
            toolchain {
                languageVersion = JavaLanguageVersion.of(libs.versions.java.get().toInt())
            }
        }

        tasks.named<Jar>("jar") {
            from(layout.projectDirectory.file("LICENSE")) {
                into("META-INF")
            }
        }

        // provided：主代码编译期需要、运行时由 bootstrap 统一提供的依赖，语义同 Maven provided
        val provided = configurations.create("provided") {
            isCanBeConsumed = false
            isCanBeResolved = false
        }
        configurations.named("compileOnly") { extendsFrom(provided) }

        // 所有 Java 模块共用的依赖，模块 build.gradle.kts 不再重复声明
        // 注解处理器不随依赖传递，统一挂在这里；MapStruct 处理器只处理带 @Mapper 的类型，其余模块不受影响
        dependencies {
            // Lombok 注解编译期可见；处理器只放在注解处理路径，不进入编译类路径
            "compileOnly"(libs.lombok)
            "annotationProcessor"(libs.lombok)
            "annotationProcessor"(libs.mapstruct.processor)
            "annotationProcessor"(libs.lombok.mapstruct.binding)
        }

        // 非 common 模块源码沿用 i18n/messages 与 ValidationMessages 便于 IDE 补全，构建时按模块名重命名避免类路径遮蔽
        if (project.name != "panova-boot-common") {
            val moduleName = project.name
            val localeSuffix = Regex("""^(?:_[a-zA-Z]{2,3}(?:_[a-zA-Z0-9]{2,4})*)?\.properties$""")
            tasks.named<ProcessResources>("processResources") {
                filesMatching(listOf("i18n/messages.properties", "i18n/messages_*.properties")) {
                    val suffix = name.removePrefix("messages")
                    if (localeSuffix.matches(suffix)) {
                        name = "$moduleName-messages$suffix"
                    }
                }
                filesMatching(listOf("ValidationMessages.properties", "ValidationMessages_*.properties")) {
                    val suffix = name.removePrefix("ValidationMessages")
                    if (localeSuffix.matches(suffix)) {
                        relativePath = RelativePath(true, "i18n", "$moduleName-validation-messages$suffix")
                    }
                }
            }
        }

        // 模块带手写配置元数据时，编译前先处理资源，供 spring-boot-configuration-processor 合并
        if (file("src/main/resources/META-INF/additional-spring-configuration-metadata.json").exists()) {
            tasks.named<JavaCompile>("compileJava") {
                inputs.files(tasks.named("processResources"))
            }
        }

        // 把 MapStruct / Lombok 生成的代码目录标成源码根，IDE 里少报红
        extensions.configure<org.gradle.plugins.ide.idea.model.IdeaModel> {
            module {
                generatedSourceDirs.add(file("build/generated/sources/annotationProcessor/java/main"))
            }
        }

        // 保留方法参数名，使 @PathVariable / @RequestParam 可省略 value
        tasks.withType<JavaCompile>().configureEach {
            options.compilerArgs.addAll(listOf("-parameters", "-Xlint:deprecation", "-Xlint:unchecked", "-Xlint:rawtypes"))
        }

        // Lombok 生成的构造器与访问器不在源码文档树中，忽略缺失项提示，保留引用和语法校验
        tasks.withType<Javadoc>().configureEach {
            (options as StandardJavadocDocletOptions).addBooleanOption("Xdoclint:all,-missing", true)
            onlyIf("模块包含可生成文档的类型") {
                source.files.any { it.name != "package-info.java" }
            }
        }

        // Spotless 基础卫生检查 Java 代码格式化主导权交给 IntelliJ（开发者本机 Format Code / Format on Save），
        // Spotless 仅在 CI 和本地检查中处理未使用的 import、文件末尾换行、行尾空白和行首 tab
        // 不再加载 Eclipse formatter（粒度不足以匹配 IntelliJ 的列对齐风格）
        extensions.configure<SpotlessExtension> {
            java {
                target("src/**/*.java")
                targetExclude("src/main/generated/**/*.java")
                leadingTabsToSpaces(4)
                removeUnusedImports()
                trimTrailingWhitespace()
                endWithNewline()
            }
        }

        // Checkstyle 代码规范检查
        extensions.configure<CheckstyleExtension> {
            toolVersion = libs.versions.checkstyle.get()
            configFile = rootProject.file("gradle/checkstyle/checkstyle.xml")
            isShowViolations = true
        }

        tasks.withType<Checkstyle>().configureEach {
            reports {
                xml.required.set(true)
                html.required.set(true)
            }
        }

        tasks.named("check") {
            dependsOn("javadoc", "spotlessCheck", "verifyNoDirectHutoolDependency", "verifyModuleConventions")
        }
    }
}
