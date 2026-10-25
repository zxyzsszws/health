# =============================================================
# P6 · haiwu-community 运行镜像（JRE 17）
#
# 前置：在 backend/ 下执行 `mvn -q package -DskipTests`，产出可执行 fat jar
# （父 POM 的 spring-boot-maven-plugin 已绑定 repackage，jar 里是 BOOT-INF 布局）。
#
# 为什么不在镜像里跑 Maven 构建：本项目有 10 个模块、依赖树 600 MB 级，
# 容器内重新下载既慢又要求构建期能访问全部仓库。宿主机已构建好的 jar
# 直接拷进运行层，镜像只负责“跑”，构建与运行职责分开。
#
# 构建上下文必须是 backend/（父 POM + 兄弟模块的 jar 都在），
# 所以 COPY 路径带模块名前缀；backend/.dockerignore 已把各模块 target 下的
# 中间产物排除，只放行这 6 个可执行 jar。
# =============================================================
FROM eclipse-temurin:17-jre

# tzdata 让容器内 LocalDateTime.now() 与 MySQL 的 +08:00 对齐；
# temurin 基础镜像基于 Ubuntu，apt 列表已在镜像里，装完即删以控制层大小。
RUN apt-get update \
 && apt-get install -y --no-install-recommends tzdata \
 && rm -rf /var/lib/apt/lists/*
ENV TZ=Asia/Shanghai

# 非 root 运行：容器逃逸面收窄，且 Spring Boot 的临时目录落在 /tmp 仍可写。
#
# 用 10001 而不是惯用的 1000：eclipse-temurin:17-jre（基于 Ubuntu）**自带** ubuntu 用户，
# 其 uid/gid 恰好是 1000，`groupadd --gid 1000` 会直接报 "GID '1000' already exists"
# 并让构建失败。10001 落在系统预留区之外、又不与内置用户冲突。
RUN groupadd --system --gid 10001 haiwu \
 && useradd --system --uid 10001 --gid haiwu --create-home haiwu

WORKDIR /app
COPY --chown=haiwu:haiwu haiwu-community/target/haiwu-community-1.0-SNAPSHOT.jar /app/app.jar

USER haiwu

# MaxRAMPercentage 而不是固定 -Xmx：compose 里给了 mem_limit 时 JVM 会自动跟随，
# 改内存不用改镜像。UseContainerSupport 在 17 上默认开启，这里显式写出来便于排查。
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseContainerSupport -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai"

EXPOSE 8085

# exec 形式让 java 成为 PID 1，docker stop 的 SIGTERM 能直达 JVM，
# Spring 的优雅停机（management.server.shutdown.graceful）才有机会执行。
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
