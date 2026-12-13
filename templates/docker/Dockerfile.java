# Spring Boot app built with the Maven wrapper.
# Copy to apps/<app>/Dockerfile. Keep the Java major version equal to the one in mise.toml.
# Tests are skipped here because CI already ran them on the same commit.

FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -ntp dependency:go-offline
COPY src/ src/
RUN ./mvnw -B -ntp package -DskipTests && cp target/*.jar /src/app.jar

FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 app
WORKDIR /app
COPY --from=build /src/app.jar app.jar
# Numeric UID so Kubernetes can verify runAsNonRoot.
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
