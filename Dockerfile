# Official Playwright for Java image (matches playwright.version=1.66.0 in pom.xml)
# Includes JDK 25 (compiles maven.compiler.release=21), Maven, and pre-installed Chromium + OS deps.
FROM mcr.microsoft.com/playwright/java:v1.66.0-noble

WORKDIR /app

# Copy pom.xml first so Docker caches downloaded Maven dependencies across builds
COPY pom.xml .
RUN mvn -B dependency:go-offline

# Copy TestNG suite and project source/resources
COPY testng.xml .
COPY src ./src

# Pre-compile main and test sources
RUN mvn -B test-compile

# Default command runs the TestNG suite headlessly in Chromium
CMD ["mvn", "-B", "test", "-Dheadless=true"]
