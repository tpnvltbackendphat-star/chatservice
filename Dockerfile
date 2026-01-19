# syntax=docker/dockerfile:1

# ---------- BUILD STAGE ----------
FROM amazoncorretto:21-alpine-jdk AS builder
WORKDIR /workspace/app

COPY .mvn/ .mvn
COPY mvnw pom.xml ./
COPY src ./src

RUN chmod +x mvnw
RUN ./mvnw -P local -DskipTests clean package \
    && cp $(find target -maxdepth 1 -type f -name "*.jar" ! -name "*-plain.jar" ! -name "*sources*" | head -n 1) target/app.jar


# ---------- RUNNER STAGE ----------
FROM amazoncorretto:21-alpine-jdk AS runner
WORKDIR /app

COPY --from=builder /workspace/app/target/app.jar /app/app.jar

# Gateway default port
EXPOSE 8085

ENV ACTIVE_PROFILE=dev

ENTRYPOINT ["sh","-c","java -Dserver.port=${PORT:-8085} -jar /app/app.jar"]
