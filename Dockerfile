FROM azul/zulu-openjdk-alpine:25-jre

LABEL maintainer="ZCLabs (https://panova.zclabs.dev)"
LABEL org.opencontainers.image.title="panova-boot"
LABEL org.opencontainers.image.description="panova-boot backend service"

WORKDIR /app

COPY panova-boot-bootstrap/build/libs/*.jar app.jar

ENV SPRING_PROFILES_ACTIVE=prod
ENV TZ=Asia/Shanghai

# tianai 行为验证码用 Java2D 生成图片，Alpine 镜像需要补上 fontconfig 和一套基础字体
# 为固定 UID/GID (10001:10001) 的非 root 运行账号 panova 准备统一可写目录 /app/panova-data（logs 存放应用与执行器日志，files 存放上传文件），保持 app.jar 只读
RUN apk add --no-cache tzdata fontconfig ttf-dejavu && \
    ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone && \
    addgroup -g 10001 -S panova && adduser -u 10001 -S panova -G panova && \
    mkdir -p /app/panova-data/logs /app/panova-data/files && \
    chown -R panova:panova /app/panova-data && chown root:root /app/app.jar && chmod 444 /app/app.jar

USER panova

EXPOSE 8080

ENTRYPOINT ["java", "-Djava.awt.headless=true", "-jar", "app.jar"]
