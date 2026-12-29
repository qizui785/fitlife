# 构建阶段：用 Maven 镜像编译，产物只带走 jar，最终镜像不带构建工具
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# 国内服务器直连 Maven Central 很慢，构建时走阿里云镜像
COPY docker-settings.xml /root/.m2/settings.xml

# 先拷 pom 再拷源码，源码变动时不会重复下载依赖
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q clean package -DskipTests

# 运行阶段：只要 JRE，镜像更小
FROM eclipse-temurin:17-jre
WORKDIR /app

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms256m -Xmx512m -Duser.timezone=Asia/Shanghai"

COPY --from=build /build/target/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
