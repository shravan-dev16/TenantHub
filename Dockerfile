FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system tenanthub && useradd --system --gid tenanthub tenanthub
COPY --from=build /app/target/tenanthub-0.0.1-SNAPSHOT.jar /app/app.jar
USER tenanthub
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
