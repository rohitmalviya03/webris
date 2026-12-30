FROM maven:3.9.6-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn clean package -DskipTests -B

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN addgroup -S ris && adduser -S ris -G ris
COPY --from=build /app/target/ris-backend-1.0.0.jar app.jar
RUN chown ris:ris app.jar
# Uploaded files (report formats, logos) live here; mount a volume on it so they survive rebuilds
RUN mkdir -p /app/uploads && chown -R ris:ris /app/uploads
VOLUME /app/uploads
USER ris
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "-Djava.security.egd=file:/dev/./urandom", "app.jar"]
