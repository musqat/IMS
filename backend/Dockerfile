# 1단계: 빌드
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /app
COPY gradlew .
COPY gradle gradle
COPY build.gradle .
COPY settings.gradle .
RUN chmod +x gradlew
# 의존성만 먼저 캐시
RUN ./gradlew dependencies --no-daemon -q || true
COPY src src
RUN ./gradlew bootJar --no-daemon -x test

# 2단계: 실행
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=builder /app/build/libs/*.jar app.jar
EXPOSE 8080

# 메모리 옵션 · TLS 버전 · 시간대 고정
# 시간대는 JRE 내장 데이터 사용(alpine tzdata 불필요). DB 세션 시간대도 JDBC 드라이버가 JVM 기준으로 설정
ENTRYPOINT ["java", \
  "-XX:MaxRAMPercentage=70.0", \
  "-XX:+ExitOnOutOfMemoryError", \
  "-Djdk.tls.client.protocols=TLSv1.2", \
  "-Duser.timezone=Asia/Seoul", \
  "-jar", "app.jar"]
