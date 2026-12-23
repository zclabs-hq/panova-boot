// log-storage-api：日志存储读写契约，项目内只依赖 common
plugins {
    `java-library`
}

dependencies {
    implementation(project(":panova-boot-common"))
}
