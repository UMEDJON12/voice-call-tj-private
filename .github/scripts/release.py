import hashlib
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path
from zipfile import ZipFile

apk = Path(sys.argv[1])
info = Path(sys.argv[2]).read_text()
cert = Path(sys.argv[3]).read_text()
expected_version = sys.argv[4]
resources_path = Path(sys.argv[5])
dex_path = Path(sys.argv[6])
android = "{http://schemas.android.com/apk/res/android}"

package, code, name = re.search(
    r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", info
).groups()
assert package == "com.umedjon.voicecalltj", package
assert name == expected_version, (name, expected_version)

manifest_path = Path(sys.argv[2]).with_name("manifest.xml")
manifest = ET.parse(manifest_path).getroot()
sdk = manifest.find("uses-sdk")
assert sdk is not None
for attr, expected in [("minSdkVersion", 26), ("targetSdkVersion", 36)]:
    actual = sdk.attrib[android + attr]
    assert re.fullmatch(str(expected) + r"(?:\.0)?", actual), (attr, actual)

permissions = {
    node.attrib[android + "name"]: node.attrib.get(android + "maxSdkVersion")
    for node in manifest.findall("uses-permission")
}
for required in [
    "android.permission.RECORD_AUDIO",
    "android.permission.READ_CONTACTS",
    "android.permission.CALL_PHONE",
    "android.permission.READ_PHONE_STATE",
    "android.permission.INTERNET",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
    "android.permission.REQUEST_INSTALL_PACKAGES",
]:
    assert required in permissions, required
assert "android.permission.MANAGE_EXTERNAL_STORAGE" not in permissions

application = manifest.find("application")
assert application is not None
assert application.attrib.get(android + "usesCleartextTraffic") == "false"
assert application.attrib.get(android + "allowBackup") == "false"

services = {
    node.attrib.get(android + "name", "").split(".")[-1]: node
    for node in application.findall("service")
}
for sname in ["VoiceCallTileService", "UpdateDownloadService", "UpdateJobService"]:
    assert sname in services, sname

fingerprint = re.search(r"certificate SHA-256 digest: ([a-f0-9]{64})", cert)[1]
expected_fp = Path(".github/signing.sha256").read_text().strip()
assert fingerprint == expected_fp, (fingerprint, expected_fp)
assert Path("app/build/outputs/mapping/release/mapping.txt").stat().st_size > 0

resources = resources_path.read_text(errors="replace")
for locale in ("ru", "tg", "en"):
    assert re.search(r"\(" + locale + r"\)", resources), locale

dex_text = dex_path.read_text(errors="replace")
defined_classes = set()
for line in dex_text.splitlines():
    m = re.match(r"^\s*C\s+\S+\s+\d+\s+\d+\s+\d+\s+(\S+)\s*$", line)
    if m:
        defined_classes.add(m.group(1))

required_classes = [
    "com.umedjon.voicecalltj.tinyasr.TinyAsrNative",
    "com.umedjon.voicecalltj.contacts.ContactMatcher",
    "com.umedjon.voicecalltj.contacts.SimHelper",
    "com.umedjon.voicecalltj.service.VoiceCallTileService",
    "com.umedjon.voicecalltj.updates.UpdateInfo",
]
missing = [c for c in required_classes if c not in defined_classes]
assert not missing, ("missing R8 classes", missing)

with ZipFile(apk) as archive:
    names = archive.namelist()
    assert not any(n.endswith((".p12", ".jks", ".session", ".env")) for n in names)
    assert not any("Full-Source-PRIVATE" in n for n in names)
    assert "lib/arm64-v8a/libtinyasr_jni.so" in names, "Missing libtinyasr_jni.so!"
    for a in (
        "assets/tinyasr/silero_vad.onnx",
        "assets/tinyasr/tg.tzf.gzip",
        "assets/tinyasr/en-ru-uk.tzf.gzip",
    ):
        assert a in names, f"Missing {a}"
    assert archive.getinfo("assets/tinyasr/tg.tzf.gzip").file_size >= 30_000_000, "tg.tzf.gzip truncated"
    assert archive.getinfo("assets/tinyasr/en-ru-uk.tzf.gzip").file_size >= 30_000_000, "en-ru-uk.tzf.gzip truncated"

notes = json.loads(Path("changelog.json").read_text(encoding="utf-8"))
for lang in ("ru", "tg", "en"):
    assert notes.get(lang, "").strip(), lang

update = {
    "packageName": package,
    "versionName": name,
    "versionCode": int(code),
    "minSdk": 26,
    "targetSdk": 36,
    "size": apk.stat().st_size,
    "apkUrl": f"https://github.com/UMEDJON12/voice-call-tj-updates/releases/download/v{name}/VoiceCallTJ-{name}.apk",
    "sha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
    "certificateSha256": fingerprint,
    "changelog": notes["ru"],
    "changelogs": notes,
}
Path("update.json").write_text(json.dumps(update, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

print(f"Certificate SHA-256: {fingerprint}")
print(f"APK size: {apk.stat().st_size / (1024 * 1024):.2f} MB")
print("Post-R8 verified: ru/tg/en, libtinyasr_jni.so, TinyASR assets, ContactMatcher, SimHelper, Updates, signature.")
