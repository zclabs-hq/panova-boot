// message-channel-api：消息通道契约与共用支撑，项目内只依赖 common
plugins {
    `java-library`
}

dependencies {
    implementation(project(":panova-boot-common"))

    // 供即时通讯发送器基类与驱动支撑复用 RestClient 构建与异常归类，运行时由宿主提供
    provided(libs.spring.boot.starter.restclient)
}
