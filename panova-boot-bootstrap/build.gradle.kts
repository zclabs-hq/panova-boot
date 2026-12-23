// 启动模块：应用入口，聚合各业务模块与插件实现
plugins {
    java
    alias(libs.plugins.spring.boot)
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    workingDir = rootProject.projectDir
}

tasks.named<Jar>("bootJar") {
    from(rootProject.layout.projectDirectory.file("LICENSE")) {
        into("META-INF")
    }
}

val assembledProjects = listOf(":panova-boot-modules", ":panova-boot-plugins")
    .flatMap { project(it).childProjects.values }
    .sortedBy { it.path }

val demoProjects = rootProject.findProject(":panova-boot-demo")
    ?.childProjects
    .orEmpty()
    .toSortedMap()

val selectedDemo = providers.gradleProperty("panovaDemo").orNull?.let { raw ->
    if (!raw.matches(Regex("[a-z][a-z0-9-]*"))) {
        throw GradleException(
            "非法的 panovaDemo 参数：$raw（每次仅支持指定一个已发现的示例模块名，例如 -PpanovaDemo=open-demo）"
        )
    }
    demoProjects[raw] ?: throw GradleException(
        "未发现示例模块 $raw（当前可用：${demoProjects.keys.ifEmpty { listOf("无") }.joinToString(", ")}）"
    )
}

sourceSets.test {
    (assembledProjects + project(":panova-boot-common") + project(":panova-boot-infrastructure")).forEach { part ->
        java.srcDir(part.file("src/assemblyTest/java"))
        resources.srcDir(part.file("src/assemblyTest/resources"))
    }
}

dependencies {
    implementation(project(":panova-boot-infrastructure"))
    assembledProjects.forEach { part ->
        if (part.name.endsWith("-api")) {
            testImplementation(part)
        } else {
            implementation(part)
        }
    }
    selectedDemo?.let { developmentOnly(it) }

    implementation(libs.spring.boot.starter.actuator)
    runtimeOnly(libs.postgresql)

    annotationProcessor(libs.spring.boot.configuration.processor)

    // 各模块的装配测试由本模块执行，测试依赖只在这里声明，其他模块不带测试依赖
    testImplementation(libs.spring.boot.starter.test)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.h2)
    testImplementation(libs.archunit.junit5)

    // 迁移校验测试直接调用 Flyway API；Flyway 只在 infrastructure 内部使用，不对外导出
    testImplementation(libs.spring.boot.starter.flyway)
    testImplementation(libs.flyway.database.postgresql)
    testImplementation(libs.spring.security.crypto)
    testImplementation(libs.spring.boot.starter.data.redis)
    testImplementation(libs.spring.boot.starter.aspectj)
    testImplementation(libs.spring.boot.starter.restclient)
    testImplementation(libs.sa.token.jwt)
    testImplementation(libs.altcha)
    testImplementation(libs.fesod.sheet)
}

// 常规 test 排除 archunit 标签；架构规则用例只由手工任务 archTest 执行，不挂入 check
tasks.withType<Test>().configureEach {
    // 让代码和迁移脚本检查直接扫描参与本次构建的模块，包括仓外的真实源码。
    val roots = assembledProjects.map { it.projectDir }
    systemProperty("panova.test.projects", roots.joinToString(File.pathSeparator))
    inputs.files(roots.map { it.resolve("src/main") }).withPathSensitivity(PathSensitivity.RELATIVE)
    // 兜底把日志目录指向构建产物目录，防止加载 logback-spring.xml 时污染模块目录
    systemProperty("panova.log.path", layout.buildDirectory.dir("test-logs").get().asFile.absolutePath)
    useJUnitPlatform {
        if (name != "archTest") {
            excludeTags("archunit")
        }
    }
}

tasks.register<Test>("archTest") {
    description = "手工触发的 ArchUnit 架构规则校验（标签 archunit）"
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("archunit")
    }
}
