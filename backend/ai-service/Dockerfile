# Build Stage
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app

# Copy root pom and modules needed for ai-service
COPY pom.xml /app/pom.xml
COPY common /app/common
COPY ai-service /app/ai-service

# Remove sibling services from reactor so Maven only builds common and ai-service
RUN sed -i -E '/<module>(auth-service|course-service|discovery-service|api-gateway|media-service|payment-service|notification-service)<\/module>/d' /app/pom.xml

RUN mvn clean package -DskipTests -pl common,ai-service -am

# Runtime Stage
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring
COPY --from=build /app/ai-service/target/*.jar app.jar
EXPOSE 8086
ENTRYPOINT ["java", "-Djava.security.egd=file:/dev/./urandom", "-jar", "app.jar"]
