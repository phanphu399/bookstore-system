# =====================================================================
#  AI Bookstore — backend Dockerfile (multi-stage)
#  Build: Maven → Run: Eclipse Temurin JRE 21
#  Sử dụng: SPRING_PROFILES_ACTIVE=docker (xem infra/docker-compose.prod.yml)
# =====================================================================

# ---------- Build stage ----------
FROM maven:3.9-eclipse-temurin-21 AS builder
WORKDIR /app

# Cache dependencies trước (chỉ copy pom những lần đầu build sẽ chậm 1 lần)
COPY pom.xml .
RUN mvn -q -B dependency:go-offline

COPY src ./src
RUN mvn -q -B -DskipTests package

# ---------- Run stage ----------
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

# Import Supabase Root CA vào Java cacerts truststore để JVM tin cậy SSL của Supabase
COPY --from=builder /app/src/main/resources/supabase-root.crt /usr/local/share/ca-certificates/supabase-root.crt
RUN update-ca-certificates && \
    keytool -importcert -trustcacerts -cacerts -storepass changeit -noprompt -alias supabase -file /usr/local/share/ca-certificates/supabase-root.crt

# Chạy bằng user không root (best practice)
RUN useradd --create-home --uid 1000 appuser

COPY --from=builder /app/target/bookstore-backend-0.1.0-SNAPSHOT.jar app.jar
# Upload PDF ghi vào ${DOCUMENT_STORAGE_ROOT:-./data/documents} → ngầm định /app/data/documents.
# WORKDIR /app do root sở hữu nên appuser không tạo được thư mục → AccessDenied khi upload.
# Phải chown /app (hoặc đặt DOCUMENT_STORAGE_ROOT vào thư mục writable).
RUN chown -R appuser:appuser /app

USER appuser
EXPOSE 8081

# PORT có thể bị nền tảng (Render/HF) đè bằng biến PORT → Spring đọc ${PORT:8081}
ENV SPRING_PROFILES_ACTIVE=docker
# 96m metaspace quá thấp cho stack này (Spring Boot + Hibernate + gRPC/Netty + PDFBox)
# → OutOfMemoryError: Metaspace. Cân đối lại cho vừa container 512MB.
ENV JAVA_OPTS="-Xms64m -Xmx256m -XX:MaxMetaspaceSize=220m -XX:MaxDirectMemorySize=48m -XX:ReservedCodeCacheSize=48m -Xss256k -XX:+UseSerialGC -Djava.net.preferIPv4Stack=true -Djava.net.preferIPv4Addresses=true"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]