from pathlib import Path
import re
import xml.etree.ElementTree as ET


reports = [
    path for path in Path(".").rglob("TEST-*.xml")
    if "test-results" in path.parts and "test" in path.parts
]
print(f"::notice::Scanning {len(reports)} Gradle JUnit XML result files for failures")
found = False
for report_path in reports:
    try:
        root = ET.parse(report_path).getroot()
    except (ET.ParseError, OSError) as error:
        print(f"::warning::Could not read {report_path}: {error}")
        continue
    for case in root.iter("testcase"):
        for failure in (*case.findall("failure"), *case.findall("error")):
            found = True
            details = " ".join(part for part in (failure.get("message", ""), failure.text or "") if part)
            details = re.sub(r"\s+", " ", details).strip()
            details = details[:2500]
            print(f"::error::Failed test {case.get('classname')}.{case.get('name')} ({report_path}): {details}")

if not found:
    print("No JUnit failure details were found in Gradle test-result XML files.")
