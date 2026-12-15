# Build from the repository root:  docker build -f server/Dockerfile -t divine-harmony-server .
FROM gradle:8.9-jdk17 AS build
WORKDIR /src
COPY server ./server
# Build the server on its own, so the image needs no Android SDK.
RUN printf 'pluginManagement { repositories { mavenCentral(); gradlePluginPortal() } }\ndependencyResolutionManagement { repositories { mavenCentral() } }\nrootProject.name = "divine-harmony"\ninclude(":server")\n' > settings.gradle.kts \
 && printf 'plugins {\n  id("org.jetbrains.kotlin.jvm") version "2.3.0" apply false\n  id("org.jetbrains.kotlin.plugin.serialization") version "2.3.0" apply false\n}\n' > build.gradle.kts \
 && gradle --no-daemon :server:installDist

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/server/build/install/server /app
ENV PORT=8080 DATABASE=/data/divine-harmony.db
VOLUME /data
EXPOSE 8080
CMD ["/app/bin/server"]
