#!/bin/bash
set -e

mkdir -p /app/reports/testng /app/reports/jmeter

echo "=== 1. Running TestNG + Playwright ==="
MVN_ARGS=(-B clean test)
if [ -n "${ERPNEXT_BASE_URL:-}" ]; then
  MVN_ARGS+=("-DbaseUrl=${ERPNEXT_BASE_URL}")
fi
if [ -n "${TESTNG_SUITE:-}" ]; then
  MVN_ARGS+=("-DsuiteXmlFile=${TESTNG_SUITE}")
fi

# Continue even if a test fails so JMeter and reporting still run
mvn "${MVN_ARGS[@]}" || TESTNG_EXIT=$?

# Copy TestNG / Surefire reports
cp -r target/surefire-reports/* /app/reports/testng/ 2>/dev/null || true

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
