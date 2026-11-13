#!/usr/bin/env python3
"""Validate a CI bundle before it can change the running application."""
import hashlib
import re
import shutil
import sys
import tarfile
import zipfile
from pathlib import Path

MAX_JAR_BYTES = 256 * 1024 * 1024


def unpack(archive_path, destination):
    archive_path, destination = Path(archive_path), Path(destination)
    if archive_path.stat().st_size > MAX_JAR_BYTES + 1024 * 1024:
        raise ValueError("Release archive is too large")
    with tarfile.open(archive_path, "r:") as archive:
        members = archive.getmembers()
        if len(members) != 2 or {m.name for m in members} != {"app.jar", "app.jar.sha256"}:
            raise ValueError("Expected only app.jar and app.jar.sha256")
        if not all(m.isfile() for m in members):
            raise ValueError("Links and directories are not allowed")
        if not 0 < archive.getmember("app.jar").size <= MAX_JAR_BYTES:
            raise ValueError("Invalid JAR size")
        if archive.getmember("app.jar.sha256").size > 256:
            raise ValueError("Invalid checksum file")
        checksum = archive.extractfile("app.jar.sha256").read().decode("ascii")
        match = re.fullmatch(r"([0-9a-f]{64})  app\.jar\r?\n?", checksum)
        if not match:
            raise ValueError("Invalid checksum format")
        jar_path = destination / "app.jar"
        with archive.extractfile("app.jar") as source, jar_path.open("xb") as target:
            shutil.copyfileobj(source, target)
    with jar_path.open("rb") as jar:
        actual = hashlib.file_digest(jar, "sha256").hexdigest()
    if actual != match.group(1):
        raise ValueError("JAR checksum does not match")
    with zipfile.ZipFile(jar_path) as jar:
        if "BOOT-INF/classes/kg/attractor/sapargo/SapargoApplication.class" not in jar.namelist():
            raise ValueError("The archive is not a SAPARGO executable JAR")
        if "BOOT-INF/classes/static/index.html" not in jar.namelist():
            raise ValueError("The JAR does not include the frontend")
    return actual


if __name__ == "__main__":
    try:
        print(unpack(sys.argv[1], sys.argv[2]))
    except (ValueError, OSError, tarfile.TarError, zipfile.BadZipFile) as error:
        sys.exit(f"Invalid release: {error}")
