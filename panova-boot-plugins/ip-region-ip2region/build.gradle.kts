// ip-region-ip2region：ip2region 归属地实现
plugins {
    `java-library`
}

dependencies {
    implementation(project(":panova-boot-common"))
    implementation(project(":panova-boot-plugins:ip-region-api"))
    implementation(libs.ip2region)
    implementation(libs.slf4j.api)

    // 只用自动装配与配置绑定注解，运行时由 bootstrap 提供
    provided(libs.spring.boot.autoconfigure)
    annotationProcessor(libs.spring.boot.configuration.processor)
}
