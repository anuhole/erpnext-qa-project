#!/usr/bin/env bash
set -u

REPORT_ROOT="/app/reports"
TESTNG_REPORT_DIR="${REPORT_ROOT}/testng"
JMETER_REPORT_DIR="${REPORT_ROOT}/jmeter"
ALLURE_REPORT_DIR="${REPORT_ROOT}/allure-results"

mkdir -p "${TESTNG_REPORT_DIR}" "${JMETER_REPORT_DIR}" "${ALLURE_REPORT_DIR}"

OVERALL_EXIT=0

run_maven_suite() {
  local label="$1"
  local suite_file="$2"
  local do_clean="$3"
  local out_dir="${TESTNG_REPORT_DIR}/${label}"

  mkdir -p "${out_dir}"
  rm -rf target/surefire-reports

  local mvn_args=("-B")
  if [[ "${do_clean}" == "true" ]]; then
    mvn_args+=("clean")
  fi
  mvn_args+=("test" "-DsuiteXmlFile=${suite_file}")
  if [[ -n "${ERPNEXT_BASE_URL:-}" ]]; then
    mvn_args+=("-DbaseUrl=${ERPNEXT_BASE_URL}")
  fi

  echo "Executing (${label}): mvn ${mvn_args[*]}"
  set +e
  mvn "${mvn_args[@]}"
  local suite_exit=$?
  set -e
  echo "Suite '${label}' exited with code: ${suite_exit}"

  if [[ "${suite_exit}" -ne 0 ]]; then
    OVERALL_EXIT="${suite_exit}"
  fi

  if [[ -d "target/surefire-reports" ]]; then
    cp -r target/surefire-reports/* "${out_dir}/" 2>/dev/null || true
  fi

  if [[ -d "allure-results" ]]; then
    cp -r allure-results/* "${ALLURE_REPORT_DIR}/" 2>/dev/null || true
  elif [[ -d "target/allure-results" ]]; then
    cp -r target/allure-results/* "${ALLURE_REPORT_DIR}/" 2>/dev/null || true
  fi
}

SUITE_MODE="${TESTNG_SUITE:-all}"

echo "=== [1/3] Running TestNG Suites (mode=${SUITE_MODE}) ==="
if [[ "${SUITE_MODE}" == "all" ]]; then
  run_maven_suite "ui" "src/test/resources/testng.xml" "true"
  echo "=== [2/3] Running API TestNG Suite ==="
  run_maven_suite "api" "src/test/resources/testng-api.xml" "false"
else
  run_maven_suite "custom" "${SUITE_MODE}" "true"
fi

echo "=== [3/3] Running Apache JMeter Performance Test ==="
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

echo "=== Test execution finished (OVERALL_EXIT=${OVERALL_EXIT}) ==="
exit "${OVERALL_EXIT}"
