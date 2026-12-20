# Production image. Vercel builds this file on every push to GitHub and runs it on its Container runtime.
# Locally: docker build -t nxtlvl-app . && docker run -p 8080:80 -e DATABASE_URL=postgres://... nxtlvl-app

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/target/lms-crm-*.jar app.jar
# Vercel sends traffic to port 80 unless the PORT environment variable says otherwise.
ENV PORT=80
# Always run with the production settings (PostgreSQL, sessions in the database). Startup fails without a database.
ENV SPRING_PROFILES_ACTIVE=postgres
# Use most of the instance's memory for the heap, and a quick-starting garbage collector for a single vCPU.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xshare:auto"
EXPOSE 80
ENTRYPOINT ["java", "-jar", "app.jar"]
