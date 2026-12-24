#!/bin/bash
set -e

mkdir -p /app/reports/testng /app/reports/jmeter /app/reports/browserstack

echo "=== 1. Running TestNG + Playwright (BrowserStack) ==="
if [ -z "${BROWSERSTACK_USERNAME:-}" ] || [ -z "${BROWSERSTACK_ACCESS_KEY:-}" ]; then
  echo "ERROR: BROWSERSTACK_USERNAME and BROWSERSTACK_ACCESS_KEY must be set in the environment." >&2
  TESTNG_EXIT=1
else
  MVN_ARGS=(-B clean test)
  if [ -n "${ERPNEXT_BASE_URL:-}" ]; then
    MVN_ARGS+=("-DbaseUrl=${ERPNEXT_BASE_URL}")
  fi
  if [ -n "${TESTNG_SUITE:-}" ]; then
    MVN_ARGS+=("-DsuiteXmlFile=${TESTNG_SUITE}")
  fi

  # BrowserStack SDK in pom.xml will automatically pick up browserstack.yml
  # Continue even if a test fails so JMeter and reporting still run
  mvn "${MVN_ARGS[@]}" || TESTNG_EXIT=$?
fi

# Copy TestNG / Surefire reports and BrowserStack SDK logs
cp -r target/surefire-reports/* /app/reports/testng/ 2>/dev/null || true
cp -r logs/* /app/reports/browserstack/ 2>/dev/null || true

echo "=== 2. Running JMeter Performance Tests ==="
JMETER_PLAN="src/test/jmeter/frappe_perf_test-v6.jmx"
if [ -f "$JMETER_PLAN" ]; then
  rm -rf /app/reports/jmeter/results.jtl /app/reports/jmeter/html-report
  (
    cd "$(dirname "$JMETER_PLAN")"
    jmeter -n -t "$(basename "$JMETER_PLAN")" \
      -l /app/reports/jmeter/results.jtl \
      -e -o /app/reports/jmeter/html-report \
      -j /app/reports/jmeter/jmeter.log \
      ${JMETER_ARGS:-}
  )
else
  echo "No JMeter .jmx file found at $JMETER_PLAN, skipping JMeter."
fi

exit ${TESTNG_EXIT:-0}
