// system-api：系统模块对外暴露的接口契约和 DTO，供其他模块依赖
plugins {
    `java-library`
}

dependencies {
    implementation(project(":panova-boot-common"))
}
