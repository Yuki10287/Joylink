# syntax=docker/dockerfile:1
FROM eclipse-temurin:17-jdk-jammy AS build
WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
RUN --mount=type=cache,target=/root/.m2 sh ./mvnw -B -ntp clean verify

FROM eclipse-temurin:17-jre-jammy AS runtime
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system joylink \
    && useradd --system --gid joylink --home-dir /app joylink
WORKDIR /app
RUN mkdir -p /app/runtime/covers && chown -R joylink:joylink /app/runtime
COPY --from=build --chown=joylink:joylink /workspace/target/joylink-backend-0.0.1-SNAPSHOT.jar app.jar
USER joylink
ENV JAVA_TOOL_OPTIONS="-Duser.timezone=UTC"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
