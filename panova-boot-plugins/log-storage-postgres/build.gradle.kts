// log-storage-postgres：PostgreSQL 日志存储实现
plugins {
    `java-library`
}

dependencies {
    implementation(project(":panova-boot-infrastructure"))
    implementation(project(":panova-boot-plugins:log-storage-api"))

    annotationProcessor(libs.spring.boot.configuration.processor)
}
