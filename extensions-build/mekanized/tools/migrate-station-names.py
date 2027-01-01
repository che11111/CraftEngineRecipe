"""Migrate unchanged station translations in an existing CER installation.

Usage: python3 migrate-station-names.py LANG_DIRECTORY OLD_EXTENSION_JAR NEW_EXTENSION_JAR
Requires PyYAML. CER fills in newly added languages and keys on its next load.
"""
import argparse
import json
import os
from pathlib import Path
import stat
import tempfile
from zipfile import ZipFile

import yaml


def migrate(file, previous, current):
    original = file.read_bytes()
    text = original.decode("utf-8")
    document = yaml.compose(text, Loader=yaml.SafeLoader)
    if not isinstance(document, yaml.MappingNode):
        return 0
    edits = []
    for key, value in document.value:
        if not isinstance(key, yaml.ScalarNode) or not key.value.startswith("station."):
            continue
        if not isinstance(value, yaml.ScalarNode) or value.tag != "tag:yaml.org,2002:str":
            continue
        before = previous.get(key.value)
        after = current.get(key.value)
        # A scalar shared with another key through a YAML anchor has no separate
        # source range for its aliases. Preserve that administrator configuration.
        if text[value.start_mark.index:value.end_mark.index].lstrip().startswith(("&", "!", ">", "|")):
            continue
        if value.value == before and isinstance(after, str) and before != after:
            edits.append((value.start_mark.index, value.end_mark.index, json.dumps(after, ensure_ascii=False)))
    if edits:
        for start, end, replacement in reversed(edits):
            text = text[:start] + replacement + text[end:]
        with tempfile.NamedTemporaryFile(dir=file.parent, delete=False) as tmp:
            temporary = Path(tmp.name)
        try:
            temporary.write_bytes(text.encode("utf-8"))
            temporary.chmod(stat.S_IMODE(file.stat().st_mode))
            if file.read_bytes() != original:
                raise RuntimeError(f"{file} changed during migration")
            os.replace(temporary, file)
        finally:
            temporary.unlink(missing_ok=True)
    return len(edits)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("lang_directory", type=Path)
    parser.add_argument("old_extension_jar", type=Path)
    parser.add_argument("new_extension_jar", type=Path)
    args = parser.parse_args()
    if not args.lang_directory.is_dir():
        parser.error("expected the existing extdata/mekanized/lang directory")
    with ZipFile(args.old_extension_jar) as old, ZipFile(args.new_extension_jar) as new:
        for file in sorted(args.lang_directory.glob("*.yml")):
            member = f"lang/{file.name}"
            if member in old.namelist() and member in new.namelist():
                count = migrate(file, yaml.safe_load(old.read(member)), yaml.safe_load(new.read(member)))
                print(f"{file.name}: {count} updated")
