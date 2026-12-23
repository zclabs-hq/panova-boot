// job-bridge：无 GPL 任务调度薄代理插件，通过内网 HTTP 对接独立 panova-job-server
plugins {
    `java-library`
}

dependencies {
    implementation(project(":panova-boot-infrastructure"))
    implementation(project(":panova-boot-modules:system-api"))

    implementation(libs.spring.boot.starter.restclient)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.guava)

    // 自动装配与配置绑定注解由 bootstrap 在运行时提供
    provided(libs.spring.boot.autoconfigure)
    annotationProcessor(libs.spring.boot.configuration.processor)
}
