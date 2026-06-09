FROM eclipse-temurin:17-jdk-jammy AS build
WORKDIR /workspace

COPY .mvn .mvn
COPY mvnw mvnw
COPY pom.xml pom.xml
RUN chmod +x mvnw
RUN ./mvnw -q -DskipTests dependency:go-offline

COPY src src
COPY mvnw.cmd mvnw.cmd
RUN ./mvnw -q -DskipTests package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app

ENV TZ=Asia/Tashkent

COPY --from=build /workspace/target/qarzdorlik-crm-bot-1.0.0.jar app.jar
RUN mkdir -p /app/storage

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
