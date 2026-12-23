// file-storage-local：本地磁盘文件存储实现
plugins {
    `java-library`
}

dependencies {
    implementation(project(":panova-boot-common"))
    implementation(project(":panova-boot-plugins:file-storage-api"))

    // 只用自动装配与配置绑定注解，运行时由 bootstrap 提供
    provided(libs.spring.boot.autoconfigure)
    annotationProcessor(libs.spring.boot.configuration.processor)
}
