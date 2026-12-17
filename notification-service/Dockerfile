FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY auth-service/pom.xml auth-service/pom.xml
COPY task-service/pom.xml task-service/pom.xml
COPY notification-service/pom.xml notification-service/pom.xml
COPY activity-service/pom.xml activity-service/pom.xml
COPY notification-service notification-service
RUN --mount=type=cache,id=retailflow-maven,target=/root/.m2,sharing=locked mvn -B -pl notification-service -am package -DskipTests
FROM eclipse-temurin:21.0.9_10-jre-alpine
WORKDIR /app
RUN addgroup -S retailflow && adduser -S retailflow -G retailflow
COPY --from=build /src/notification-service/target/notification-service-1.0.0.jar app.jar
USER retailflow
ENV JAVA_TOOL_OPTIONS="-Xms32m -Xmx192m -XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=48m -XX:ActiveProcessorCount=2 -Xss384k"
HEALTHCHECK --interval=20s --timeout=4s --start-period=120s --retries=5 CMD wget -q -O /dev/null http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java","-jar","app.jar"]
