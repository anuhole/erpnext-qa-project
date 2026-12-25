#!/usr/bin/env bash
set -u

REPORT_ROOT="/app/reports"
TESTNG_REPORT_DIR="${REPORT_ROOT}/testng"
JMETER_REPORT_DIR="${REPORT_ROOT}/jmeter"
ALLURE_REPORT_DIR="${REPORT_ROOT}/allure-results"
BS_REPORT_DIR="${REPORT_ROOT}/browserstack"

mkdir -p "${TESTNG_REPORT_DIR}" "${JMETER_REPORT_DIR}" "${ALLURE_REPORT_DIR}" "${BS_REPORT_DIR}"

TESTNG_EXIT=0

echo "=== [1/2] Running Playwright + TestNG + BrowserStack Suite ==="
if [[ -z "${BROWSERSTACK_USERNAME:-}" || -z "${BROWSERSTACK_ACCESS_KEY:-}" ]]; then
  echo "ERROR: BROWSERSTACK_USERNAME and/or BROWSERSTACK_ACCESS_KEY are not set." >&2
  echo "Skipping Maven TestNG run; will proceed to JMeter." >&2
  TESTNG_EXIT=1
else
  MVN_ARGS=("-B" "clean" "test")
  if [[ -n "${ERPNEXT_BASE_URL:-}" ]]; then
    MVN_ARGS+=("-DbaseUrl=${ERPNEXT_BASE_URL}")
  fi
  if [[ -n "${TESTNG_SUITE:-}" ]]; then
    MVN_ARGS+=("-DsuiteXmlFile=${TESTNG_SUITE}")
  fi

  echo "Executing: mvn ${MVN_ARGS[*]}"
  set +e
  mvn "${MVN_ARGS[@]}"
  TESTNG_EXIT=$?
  set -e
  echo "Maven exited with code: ${TESTNG_EXIT}"
fi

echo "=== Collecting TestNG, Allure, and BrowserStack Reports ==="
if [[ -d "target/surefire-reports" ]]; then
  cp -r target/surefire-reports/* "${TESTNG_REPORT_DIR}/" 2>/dev/null || true
fi

if [[ -d "allure-results" ]]; then
  cp -r allure-results/* "${ALLURE_REPORT_DIR}/" 2>/dev/null || true
elif [[ -d "target/allure-results" ]]; then
  cp -r target/allure-results/* "${ALLURE_REPORT_DIR}/" 2>/dev/null || true
fi

if [[ -d "logs" ]]; then
  cp -r logs/* "${BS_REPORT_DIR}/" 2>/dev/null || true
fi

echo "=== [2/2] Running Apache JMeter Performance Test ==="
JMETER_DIR="/app/src/test/jmeter"
JMX_FILE="frappe_perf_test-v6.jmx"
JTL_FILE="${JMETER_REPORT_DIR}/results.jtl"
HTML_DIR="${JMETER_REPORT_DIR}/html-report"
JMETER_LOG="${JMETER_REPORT_DIR}/jmeter.log"

rm -f "${JTL_FILE}"
rm -rf "${HTML_DIR}"

if [[ -f "${JMETER_DIR}/${JMX_FILE}" ]]; then
  pushd "${JMETER_DIR}" > /dev/null
  # shellcheck disable=SC2086
  jmeter -n -t "${JMX_FILE}" \
    -l "${JTL_FILE}" \
    -e -o "${HTML_DIR}" \
    -j "${JMETER_LOG}" \
    ${JMETER_ARGS:-} || echo "WARNING: JMeter exited with non-zero status ($?)"
  popd > /dev/null
else
  echo "WARNING: JMeter plan not found at ${JMETER_DIR}/${JMX_FILE}" >&2
fi

echo "=== Test execution finished (TESTNG_EXIT=${TESTNG_EXIT}) ==="
exit "${TESTNG_EXIT:-0}"
