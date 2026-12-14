# The app's image, in two stages: a JDK builds the jar, then only a JRE and the jar go into the final image.

# 1. build: the project's own Gradle wrapper, so the Gradle version is the one in gradle-wrapper.properties
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
# the build files first: this layer (Gradle and the dependencies) is cached until they change
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN sh ./gradlew --no-daemon dependencies > /dev/null
# then the code and the client page (processResources copies client/ into the jar's static/)
COPY src src
COPY client client
RUN sh ./gradlew --no-daemon bootJar

# 2. run: no JDK, no Gradle, no source code
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/build/libs/*.jar app.jar
# not as root
RUN useradd --system app
USER app
EXPOSE 8080
# settings come from environment variables (docker-compose.yml): there is no .env inside the image
ENTRYPOINT ["java", "-jar", "app.jar"]
