FROM eclipse-temurin:17.0.17_10-jdk-jammy AS build
WORKDIR /workspace
# Keep the wrapper on the ZIP archive covered by distributionSha256Sum.
RUN apt-get update \
    && apt-get install -y --no-install-recommends unzip \
    && rm -rf /var/lib/apt/lists/*
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw
COPY src/ src/
RUN ./mvnw --batch-mode --no-transfer-progress -Dmaven.test.skip=true package

FROM eclipse-temurin:17.0.17_10-jre-jammy
WORKDIR /app
RUN groupadd --system --gid 10001 vsh \
    && useradd --system --uid 10001 --gid vsh --no-create-home vsh \
    && install -d -o vsh -g vsh /app/uploads
COPY --from=build /workspace/target/volunteer-shift-hub-1.0.0.jar /app/app.jar
USER vsh
ENV VSH_UPLOAD_ROOT=/app/uploads
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
