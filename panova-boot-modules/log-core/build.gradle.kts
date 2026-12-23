// log-core：日志模块实现；对外接口在 log-api，日志读取经 log-storage-api
plugins {
    `java-library`
}

dependencies {
    implementation(project(":panova-boot-infrastructure"))
    implementation(project(":panova-boot-modules:log-api"))
    implementation(project(":panova-boot-plugins:log-storage-api"))
}
