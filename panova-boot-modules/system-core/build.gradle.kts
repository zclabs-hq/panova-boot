// system-core：系统模块业务实现（用户、权限、租户、设置、文件、消息等）
plugins {
    `java-library`
}

dependencies {
    implementation(project(":panova-boot-infrastructure"))
    implementation(project(":panova-boot-modules:log-api"))
    implementation(project(":panova-boot-modules:system-api"))
    implementation(project(":panova-boot-plugins:file-storage-api"))
    implementation(project(":panova-boot-plugins:log-storage-api"))
    implementation(project(":panova-boot-plugins:message-channel-api"))
    implementation(project(":panova-boot-plugins:oauth-login-api"))

    implementation(libs.fesod.sheet)
    // 仅使用 Java 模板渲染，不需要 Nashorn JS 引擎及其传递依赖的 ASM 7.3.1
    implementation(libs.handlebars) {
        exclude(group = "org.openjdk.nashorn", module = "nashorn-core")
    }
    implementation(libs.docx4j.jaxb.reference.impl)

    // 用户密码哈希
    implementation(libs.spring.security.crypto)
    // 消息模板：邮件正文白名单清洗
    implementation(libs.owasp.html.sanitizer)
    // 系统监控读取 Micrometer 指标和健康端点，运行时由 bootstrap 的 Actuator 提供
    provided(libs.spring.boot.starter.actuator)
    // 缩略图读取 WebP 所需的 ImageIO 插件，运行时加载
    runtimeOnly(libs.twelvemonkeys.imageio.webp)

    annotationProcessor(libs.spring.boot.configuration.processor)
}
