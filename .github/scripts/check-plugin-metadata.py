"""Check consistency of plugin compatibility metadata without an IDE SDK."""

import re
from pathlib import Path
from xml.etree import ElementTree


root = Path(__file__).resolve().parents[2]
build = (root / "build.gradle.kts").read_text(encoding="utf-8")
plugin = ElementTree.parse(root / "src/main/resources/META-INF/plugin.xml").getroot()


def build_setting(pattern):
    match = re.search(pattern, build, re.MULTILINE)
    if not match:
        raise SystemExit(f"Missing Gradle setting matching {pattern}")
    return match.group(1)


version = build_setting(r'^version\s*=\s*"([^"]+)"')
since_build = build_setting(r'sinceBuild\.set\("(\d+)"\)')
platform_version = build_setting(r'intellijIdea\("(\d{4}\.\d+)"\)')
year, release = platform_version.split(".")
platform_build = year[-2:] + release

idea_version = plugin.find("idea-version")
if idea_version is None or idea_version.get("since-build") != since_build:
    raise SystemExit("The minimum build in plugin.xml must match Gradle")
if since_build != platform_build:
    raise SystemExit("The development platform must match the minimum build")
if plugin.findtext("version") != version:
    raise SystemExit("Plugin versions in plugin.xml and Gradle do not match")
if any(name in idea_version.attrib for name in ("until-build", "strict-until-build")):
    raise SystemExit("The plugin must have no upper compatibility bound")
if not re.search(r'untilBuild\.set\(provider\s*\{\s*null\s*\}\)', build):
    raise SystemExit("Gradle must leave the upper compatibility bound unset")

print(f"Compatibility metadata is consistent: {version}, platform {platform_version}+")
