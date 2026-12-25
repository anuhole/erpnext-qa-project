#!/usr/bin/env python3
"""Parse TestNG results and create Jira Cloud Bug tickets for failed tests."""

import base64
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

REPORT_PATH = os.environ.get("TESTNG_RESULTS_XML", "reports/testng/testng-results.xml")
JIRA_URL = os.environ.get("JIRA_URL", "").rstrip("/")
JIRA_EMAIL = os.environ.get("JIRA_EMAIL", "")
JIRA_API_TOKEN = os.environ.get("JIRA_API_TOKEN", "")
JIRA_PROJECT_KEY = os.environ.get("JIRA_PROJECT_KEY", "")
BUILD_NUMBER = os.environ.get("BUILD_NUMBER", "N/A")
BUILD_URL = os.environ.get("BUILD_URL", "")
LABELS = ["automation", "jenkins", "erpnext-qa"]


def auth_headers() -> dict:
    token = base64.b64encode(f"{JIRA_EMAIL}:{JIRA_API_TOKEN}".encode("utf-8")).decode("ascii")
    return {
        "Authorization": f"Basic {token}",
        "Accept": "application/json",
        "Content-Type": "application/json",
    }


def jira_request(method: str, path: str, payload: dict | None = None) -> dict:
    url = f"{JIRA_URL}{path}"
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    req = urllib.request.Request(url, data=data, headers=auth_headers(), method=method)
    with urllib.request.urlopen(req, timeout=30) as resp:
        body = resp.read().decode("utf-8")
        return json.loads(body) if body else {}


def parse_failures(xml_path: str) -> list[dict]:
    tree = ET.parse(xml_path)
    root = tree.getroot()
    failures = []

    for cls in root.findall(".//class"):
        class_name = cls.attrib.get("name", "UnknownClass")
        for method in cls.findall("test-method"):
            if method.attrib.get("status") != "FAIL":
                continue
            if method.attrib.get("is-config", "false").lower() == "true":
                continue

            method_name = method.attrib.get("name", "unknownMethod")
            exc = method.find("exception")
            message = "No exception message captured."
            stacktrace = "No stack trace captured."

            if exc is not None:
                msg_el = exc.find("message")
                if msg_el is not None and msg_el.text:
                    message = msg_el.text.strip()
                st_el = exc.find("full-stacktrace")
                if st_el is not None and st_el.text:
                    stacktrace = st_el.text.strip()[:2500]

            failures.append(
                {
                    "class": class_name,
                    "method": method_name,
                    "message": message,
                    "stacktrace": stacktrace,
                }
            )
    return failures


def open_bug_exists(summary: str) -> str | None:
    escaped = summary.replace("\\", "\\\\").replace('"', '\\"')
    jql = (
        f'project = "{JIRA_PROJECT_KEY}" '
        f'AND issuetype = Bug '
        f'AND statusCategory != Done '
        f'AND summary ~ "\\"{escaped}\\""'
    )
    try:
        res = jira_request(
            "POST",
            "/rest/api/3/search/jql",
            {"jql": jql, "maxResults": 1, "fields": ["summary"]},
        )
        issues = res.get("issues", [])
        if issues:
            return issues[0].get("key")
    except urllib.error.HTTPError as exc:
        print(f"WARN: Duplicate check failed ({exc.code}); proceeding carefully.", file=sys.stderr)
    return None


def build_adf_description(failure: dict) -> dict:
    allure_url = f"{BUILD_URL.rstrip('/')}/allure/" if BUILD_URL else "N/A"
    content = [
        {
            "type": "paragraph",
            "content": [
                {"type": "text", "text": "Automated test failure detected in Jenkins.", "marks": [{"type": "strong"}]}
            ],
        },
        {
            "type": "bulletList",
            "content": [
                _adf_list_item("Test Class: ", failure["class"]),
                _adf_list_item("Test Method: ", failure["method"]),
                _adf_list_item("Jenkins Build: ", f"#{BUILD_NUMBER}"),
                _adf_link_item("Build URL: ", BUILD_URL),
                _adf_link_item("Allure Report: ", allure_url),
            ],
        },
        {
            "type": "heading",
            "attrs": {"level": 3},
            "content": [{"type": "text", "text": "Failure Message"}],
        },
        {
            "type": "paragraph",
            "content": [{"type": "text", "text": failure["message"]}],
        },
        {
            "type": "heading",
            "attrs": {"level": 3},
            "content": [{"type": "text", "text": "Stack Trace Snippet"}],
        },
        {
            "type": "codeBlock",
            "attrs": {"language": "java"},
            "content": [{"type": "text", "text": failure["stacktrace"]}],
        },
    ]
    return {"type": "doc", "version": 1, "content": content}


def _adf_list_item(label: str, value: str) -> dict:
    return {
        "type": "listItem",
        "content": [
            {
                "type": "paragraph",
                "content": [
                    {"type": "text", "text": label, "marks": [{"type": "strong"}]},
                    {"type": "text", "text": value},
                ],
            }
        ],
    }


def _adf_link_item(label: str, url: str) -> dict:
    if url and url.startswith(("http://", "https://")):
        val_node = {"type": "text", "text": url, "marks": [{"type": "link", "attrs": {"href": url}}]}
    else:
        val_node = {"type": "text", "text": url or "N/A"}
    return {
        "type": "listItem",
        "content": [
            {
                "type": "paragraph",
                "content": [
                    {"type": "text", "text": label, "marks": [{"type": "strong"}]},
                    val_node,
                ],
            }
        ],
    }


def create_bug(failure: dict) -> None:
    short_class = failure["class"].split(".")[-1]
    summary = f"[AutoQA] Test Failure: {short_class}.{failure['method']}"

    existing_key = open_bug_exists(summary)
    if existing_key:
        print(f"Skipping duplicate for {short_class}.{failure['method']} (open ticket: {existing_key})")
        return

    payload = {
        "fields": {
            "project": {"key": JIRA_PROJECT_KEY},
            "issuetype": {"name": "Bug"},
            "summary": summary,
            "description": build_adf_description(failure),
            "labels": LABELS,
        }
    }

    res = jira_request("POST", "/rest/api/3/issue", payload)
    print(f"Created Jira Bug {res.get('key')} for {short_class}.{failure['method']}")


def main() -> int:
    if not os.path.isfile(REPORT_PATH):
        print(f"No TestNG report found at {REPORT_PATH}. Skipping Jira bug creation.")
        return 0

    failures = parse_failures(REPORT_PATH)
    if not failures:
        print("Zero failed tests found. Skipping Jira bug creation.")
        return 0

    missing = [
        name
        for name, val in [
            ("JIRA_URL", JIRA_URL),
            ("JIRA_EMAIL", JIRA_EMAIL),
            ("JIRA_API_TOKEN", JIRA_API_TOKEN),
            ("JIRA_PROJECT_KEY", JIRA_PROJECT_KEY),
        ]
        if not val
    ]
    if missing:
        print(f"WARN: Missing Jira env vars ({', '.join(missing)}). Skipping bug creation.", file=sys.stderr)
        return 0

    print(f"Found {len(failures)} failed test(s). Processing Jira tickets...")
    for failure in failures:
        try:
            create_bug(failure)
        except urllib.error.HTTPError as exc:
            err_body = exc.read().decode("utf-8", errors="replace")
            print(f"ERROR: Jira API returned {exc.code} for {failure['method']}: {err_body}", file=sys.stderr)
        except Exception as exc:
            print(f"ERROR: Failed to create ticket for {failure['method']}: {exc}", file=sys.stderr)

    return 0


if __name__ == "__main__":
    sys.exit(main())

