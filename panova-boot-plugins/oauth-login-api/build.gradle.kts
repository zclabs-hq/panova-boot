// oauth-login-api：扫码登录契约，项目内只依赖 common
plugins {
    `java-library`
}

dependencies {
    implementation(project(":panova-boot-common"))
}
