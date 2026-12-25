FROM maven:3.9.11-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -B -ntp clean verify

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN groupadd --gid 10001 agri && useradd --uid 10001 --gid agri --no-create-home agri \
    && mkdir -p /app/data && chown agri:agri /app/data
COPY --from=build /build/target/AgriChain.jar /app/AgriChain.jar
USER agri
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/AgriChain.jar"]
