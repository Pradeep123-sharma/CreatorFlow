FROM eclipse-temurin:21-jre
WORKDIR /app
COPY target/autodm-*.jar /app/creatorflow.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/creatorflow.jar"]
