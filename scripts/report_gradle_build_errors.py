#!/usr/bin/env python3
"""Publish useful Gradle failure lines as GitHub Actions annotations."""

import re
import sys
from pathlib import Path

PATTERN = re.compile(
    r"(?i)(FAILURE: Build failed|Execution failed for task|What went wrong|"
    r"error:|cannot find symbol|symbol:|location:|Caused by:)"
)


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: report_gradle_build_errors.py <gradle-log>", file=sys.stderr)
        return 2

    log_path = Path(sys.argv[1])
    if not log_path.is_file():
        print(f"::error title=Gradle diagnostics::Build log not found: {log_path}")
        return 0

    matching_lines = [line.strip() for line in log_path.read_text(encoding="utf-8", errors="replace").splitlines()
                      if PATTERN.search(line)]
    if not matching_lines:
        print("::error title=Gradle diagnostics::No compiler or task failure details matched in the Gradle log")
        return 0

    for line in matching_lines[-30:]:
        escaped = line.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")
        print(f"::error title=Gradle diagnostic::{escaped}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
