import pathlib, re, hashlib

HOME = pathlib.Path.home()
DL = HOME / "Downloads"
ROOT = HOME / "ProjectBabyAndroid"
ALLOWED_EXT = {".kt", ".kts", ".xml", ".yml", ".yaml", ".pro", ".properties", ".txt"}

def detect_target(fname, text):
    # Ignore unrelated text files in Downloads (only process ai_studio_code* or project files)
    if fname.endswith(".txt") and not fname.startswith("ai_studio_code"):
        return None

    lines = [l.strip() for l in text.splitlines() if l.strip()]
    first = lines[0] if lines else ""

    m_path = re.search(r"(?:ProjectBabyAndroid/)?([a-zA-Z0-9_./-]+\.(?:kt|kts|xml|yml|yaml|pro|properties))", first)
    if m_path and not first.startswith(("package ", "import ", "<", "plugins", "android")):
        return m_path.group(1)

    if fname.endswith(".kt") or re.search(r"^\s*package\s+com\.projectbaby\.ai", text, re.MULTILINE):
        m_pkg = re.search(r"^\s*package\s+([a-zA-Z0-9_.]+)", text, re.MULTILINE)
        pkg_rel = m_pkg.group(1).replace(".", "/") if m_pkg else "com/projectbaby/ai"
        m_cls = re.search(
            r"^(?:public\s+|internal\s+|abstract\s+|sealed\s+|data\s+|enum\s+|annotation\s+|open\s+)*(?:class|object|interface)\s+([A-Z][A-Za-z0-9_]*)",
            text,
            re.MULTILINE
        )
        if not m_cls:
            m_cls = re.search(r"^@Composable\s+fun\s+([A-Z][A-Za-z0-9_]*)", text, re.MULTILINE)
        cls_name = m_cls.group(1) if m_cls else f"Unknown_{hashlib.md5(text.encode()).hexdigest()[:6]}"
        return f"app/src/main/java/{pkg_rel}/{cls_name}.kt"

    if "com.android.application" in text or "namespace =" in text or 'namespace "' in text:
        return "app/build.gradle.kts"
    if "rootProject.name" in text or "include(\":app\")" in text or "include(':app')" in text:
        return "settings.gradle.kts"
    if "id(\"com.android.application\")" in text and "apply false" in text:
        return "build.gradle.kts"
    if "distributionUrl=" in text:
        return "gradle/wrapper/gradle-wrapper.properties"
    if "org.gradle.jvmargs" in text or "android.useAndroidX" in text:
        return "gradle.properties"
    if "-keep " in text or "-dontwarn" in text:
        return "app/proguard-rules.pro"
    if "assembleDebug" in text or "setup-java" in text or ("jobs:" in text and "runs-on:" in text):
        return ".github/workflows/build_apk.yml"
    if "<manifest" in text:
        return "app/src/main/AndroidManifest.xml"
    if "<accessibility-service" in text:
        return "app/src/main/res/xml/accessibility_service_config.xml"
    if "<voice-interaction-service" in text:
        return "app/src/main/res/xml/voice_interaction_service.xml"
    if "<full-backup-content" in text:
        return "app/src/main/res/xml/backup_rules.xml"
    if "<data-extraction-rules" in text:
        return "app/src/main/res/xml/data_extraction_rules.xml"
    if "<network-security-config" in text:
        return "app/src/main/res/xml/network_security_config.xml"
    if "<paths" in text and ("files-path" in text or "cache-path" in text):
        return "app/src/main/res/xml/file_paths.xml"
    if "<resources" in text and "<string " in text:
        return "app/src/main/res/values/strings.xml"
    if "<resources" in text and "<style " in text:
        return "app/src/main/res/values/themes.xml"
    if "<vector" in text:
        return "app/src/main/res/drawable/ic_baby_shield.xml"
    return None

candidates = sorted(
    [p for p in DL.iterdir() if p.is_file() and p.suffix.lower() in ALLOWED_EXT],
    key=lambda p: p.stat().st_mtime
)

seen, saved, dups = {}, 0, 0
for item in candidates:
    try:
        txt = item.read_text(encoding="utf-8")
    except Exception:
        continue
    rel = detect_target(item.name, txt)
    if not rel:
        continue
    lines = txt.splitlines()
    if len(lines) >= 2 and lines[0].strip().startswith("```") and lines[-1].strip() == "```":
        txt = "\n".join(lines[1:-1]) + "\n"
    dest = ROOT / rel
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_text(txt, encoding="utf-8")
    item.unlink()
    if rel in seen:
        dups += 1
        print(f"[DUP REPLACED] {item.name} -> {rel}")
    else:
        saved += 1
        print(f"[SAVED]        {item.name} -> {rel}")
    seen[rel] = item.name

print(f"\nUnique files placed: {saved} | Duplicates cleaned: {dups}")
