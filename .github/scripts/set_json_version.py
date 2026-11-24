#!/usr/bin/env python3
"""Sets the "version" field of a JSON metadata file in place."""

import json
import sys


def main() -> int:
    if len(sys.argv) != 3:
        print("Usage: set_json_version.py <json> <version>", file=sys.stderr)
        return 2

    path, version = sys.argv[1], sys.argv[2]
    with open(path, encoding="utf-8") as handle:
        data = json.load(handle)

    data["version"] = version

    with open(path, "w", encoding="utf-8") as handle:
        handle.write(json.dumps(data, indent=2, ensure_ascii=False))

    print(f"[VERSION] {path} -> {version}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
