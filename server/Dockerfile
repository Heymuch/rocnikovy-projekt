FROM docker.io/library/eclipse-temurin:25-jdk AS build
WORKDIR /workspace

COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
COPY src/main src/main
RUN --mount=type=cache,target=/root/.gradle ./gradlew installDist --no-daemon

FROM docker.io/library/eclipse-temurin:25-jre
WORKDIR /app

COPY --from=build /workspace/build/install/fei-cargo ./

USER 1000:1000
EXPOSE 8080
CMD [ "./bin/fei-cargo" ]
