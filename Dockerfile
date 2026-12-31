# 1) React build (Vite)
FROM node:24-alpine AS web
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# 2) Spring Boot jar with the React build inside (served from /static)
FROM maven:3.9-eclipse-temurin-21 AS api
WORKDIR /app
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY src ./src
COPY --from=web /web/dist ./src/main/resources/static
RUN mvn -B -q package -DskipTests

# 3) Runtime
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app
COPY --from=api /app/target/job-match-live-*.jar app.jar
# Render's free instance has 0.1 CPU, so start-up is CPU-bound (~3 min with a plain `java -jar`).
# Unpack the jar and record a class-data-sharing (CDS) archive in a training run that stops right
# after the Spring context refresh, with every bean created so that their classes are archived too.
# It needs no database: Flyway, schema validation and JDBC
# metadata lookups are switched off for the training run only.
RUN java -Djarmode=tools -jar app.jar extract --destination extracted \
 && rm app.jar \
 && java -XX:ArchiveClassesAtExit=extracted/app.jsa -XX:TieredStopAtLevel=1 -XX:+UseSerialGC \
      -Dspring.context.exit=onRefresh -Dspring.main.lazy-initialization=false \
      -Dspring.flyway.enabled=false -Dspring.jpa.hibernate.ddl-auto=none \
      -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
      -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
      -jar extracted/app.jar \
 && chown -R app:app extracted
USER app
EXPOSE 8080
# C1-only JIT and the serial GC cost far less CPU while starting on a fraction of a core.
ENTRYPOINT ["java", "-XX:SharedArchiveFile=extracted/app.jsa", "-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC", \
            "-Xss512k", "-XX:MaxRAMPercentage=75", "-jar", "extracted/app.jar"]
