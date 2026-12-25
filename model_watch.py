"""Compare shipped IDs to the public retirement tables. No accounts or inference."""
from pathlib import Path
import re
import sys
import urllib.request

NOTICE = "https://developers.openai.com/api/docs/deprecations.md"


def defaults():
    source = (Path(__file__).parent / "src/ModelPolicy.java").read_text(encoding="utf-8")
    ids = dict(re.findall(r'\b(LUNA|TERRA|ASTRA)\s*=\s*"([^"]+)"', source))
    if len(ids) != 3 or len(set(ids.values())) != 3:
        raise ValueError("Review default model discovery in model_watch.py")
    return ids


def affected(markdown):
    result = {}
    for name in ("Upcoming deprecations", "Past deprecations"):
        title = "## " + name
        if title not in markdown:
            raise ValueError("Missing section " + title)
        section = markdown.split(title, 1)[1].split("\n## ", 1)[0]
        header = found = False
        for line in section.splitlines():
            if not line.startswith("|"):
                header = False
                continue
            cells = [c.strip() for c in line.strip("|").split("|")]
            if len(cells) < 2:
                continue
            if cells[0] == "Shutdown date":
                header = cells[1].startswith("Affected model")
            if header:
                # Never mistake a recommended replacement for a retiring model.
                for slug in re.findall(r'\x60([a-zA-Z0-9._:/-]+)\x60', cells[1]):
                    result[slug] = cells[0].strip("*")
                    found = True
        if not found:
            raise ValueError("Unrecognized retirement table in " + name)
    return result


def main():
    with urllib.request.urlopen(NOTICE, timeout=30) as response:
        entries = affected(response.read().decode("utf-8"))
    problem = False
    for role, slug in defaults().items():
        if slug in entries:
            problem = True
            print(f"REVIEW {role} {slug} shutdown {entries[slug]} — see MAINTENANCE.md")
        else:
            print(f"{role} {slug} has no exact affected-model match")
    return int(problem)


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (OSError, ValueError) as error:
        sys.exit(f"Could not verify the public model notices. {error}")
