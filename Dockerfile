# ==============================================================================
# Stage 1: Build Executable Spring Boot WAR with Maven (JDK 17)
# ==============================================================================
FROM maven:3.9.6-eclipse-temurin-17 AS builder
WORKDIR /build

COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B clean package -DskipTests

# ==============================================================================
# Stage 2: Minimal Production Runtime (JRE 17, Non-Root User, Healthcheck)
# ==============================================================================
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app

ENV TZ=Asia/Ho_Chi_Minh \
    SPRING_PROFILES_ACTIVE=prod \
    PORT=8080 \
    APP_UPLOAD_DIR=/var/app/uploads \
    JAVA_OPTS="-Xms128m -Xmx320m -XX:MaxMetaspaceSize=112m -XX:+UseG1GC -XX:+UseStringDeduplication -Djava.awt.headless=true"

RUN apt-get update && apt-get install -y --no-install-recommends curl tzdata fontconfig fonts-dejavu-core \
    && ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd -r appgroup && useradd -r -g appgroup appuser \
    && mkdir -p /var/app/uploads && chown -R appuser:appgroup /app /var/app/uploads

COPY --from=builder /build/target/*.war /app/app.war
RUN chown appuser:appgroup /app/app.war

USER appuser
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD curl -fsS "http://localhost:${PORT:-8080}/health" || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Djava.security.egd=file:/dev/./urandom -jar /app/app.war"]
