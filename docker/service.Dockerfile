# syntax=docker/dockerfile:1.7
# Shared image definition for all Spring Boot services.
#
# The build stage compiles the whole Maven reactor once and does not depend on MODULE, so BuildKit
# reuses it for every service. The runtime stage copies one module's layers, chosen by --build-arg MODULE.

FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /src
COPY pom.xml .
COPY libs libs
COPY services services
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -q -DskipTests package
# Unpack every service jar into Spring Boot layers (dependencies change rarely, application often).
RUN for jar in services/*/target/*.jar; do \
      module=$(basename "$(dirname "$(dirname "$jar")")"); \
      java -Djarmode=tools -jar "$jar" extract --layers --launcher --destination "/layers/$module"; \
    done

FROM eclipse-temurin:25-jre-alpine AS runtime
ARG MODULE
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /layers/${MODULE}/dependencies/ ./
COPY --from=build /layers/${MODULE}/spring-boot-loader/ ./
COPY --from=build /layers/${MODULE}/snapshot-dependencies/ ./
COPY --from=build /layers/${MODULE}/application/ ./
USER app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
