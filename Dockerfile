# Official Playwright Java image (includes JDK, Maven, and browsers)
FROM mcr.microsoft.com/playwright/java:v1.49.0-noble

# Set JMeter version
ARG JMETER_VERSION=5.6.3
ENV JMETER_HOME=/opt/apache-jmeter-${JMETER_VERSION}
ENV PATH="${JMETER_HOME}/bin:${PATH}"

# Install Apache JMeter
RUN apt-get update && apt-get install -y curl tar unzip ca-certificates && \
    curl -L https://archive.apache.org/dist/jmeter/binaries/apache-jmeter-${JMETER_VERSION}.tgz -o /tmp/jmeter.tgz && \
    tar -xzf /tmp/jmeter.tgz -C /opt && \
    rm /tmp/jmeter.tgz && \
    apt-get clean

WORKDIR /app

# Copy Maven & BrowserStack configs first to cache dependencies
COPY pom.xml browserstack.yml ./
RUN mvn dependency:go-offline -B

# Copy source code (includes src/test/jmeter with .jmx and users.csv)
COPY src ./src

# Copy test runner script and ensure Unix line endings + executable bit
COPY run-all-tests.sh .
RUN sed -i 's/\r$//' run-all-tests.sh && chmod +x run-all-tests.sh

# Create output directory for all reports
RUN mkdir -p /app/reports/jmeter /app/reports/testng /app/reports/allure-results /app/reports/browserstack
# Default command (can be overridden by Jenkins)
CMD ["bash"]
