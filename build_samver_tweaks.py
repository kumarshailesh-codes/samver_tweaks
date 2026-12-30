import os
import shutil
import subprocess
import sys
import zipfile

PROJ = os.path.dirname(os.path.abspath(__file__))
if not os.path.exists(os.path.join(PROJ, "AndroidManifest.xml")):
    PROJ = os.path.join(PROJ, "samver_tweaks")

BUILD = os.path.join(PROJ, "build")
if os.path.exists(BUILD):
    shutil.rmtree(BUILD)
os.makedirs(BUILD)


def find_tool(env_var, fallback):
    return os.environ.get(env_var) or fallback


SDK = find_tool("ANDROID_SDK_ROOT", os.environ.get("ANDROID_HOME", ""))
if not SDK:
    print("ERROR: Set ANDROID_SDK_ROOT (or ANDROID_HOME) environment variable.", file=sys.stderr)
    sys.exit(1)

JAVA_HOME = os.environ.get("JAVA_HOME", "")
JDK_BIN = os.path.join(JAVA_HOME, "bin") if JAVA_HOME else ""
BT_VER = os.environ.get("ANDROID_BUILD_TOOLS", "36.0.0")
PLATFORM = os.environ.get("ANDROID_PLATFORM", "android-35")

BT = os.path.join(SDK, "build-tools", BT_VER)
ANDROID_JAR = os.path.join(SDK, "platforms", PLATFORM, "android.jar")
EXE = ".exe" if os.name == "nt" else ""

AAPT2 = os.path.join(BT, "aapt2" + EXE)
JAVAC = os.path.join(JDK_BIN, "javac" + EXE) if JDK_BIN else "javac"
JAVA = os.path.join(JDK_BIN, "java" + EXE) if JDK_BIN else "java"
KEYTOOL = os.path.join(JDK_BIN, "keytool" + EXE) if JDK_BIN else "keytool"
D8_JAR = os.path.join(BT, "lib", "d8.jar")
ZIPALIGN = os.path.join(BT, "zipalign" + EXE)
APKSIGNER_JAR = os.path.join(BT, "lib", "apksigner.jar")

# 1. Compile resources
res_zip = os.path.join(BUILD, "res.zip")
subprocess.check_call([AAPT2, "compile", "--dir", os.path.join(PROJ, "res"), "-o", res_zip])

# 2. Link resources & generate R.java
gen_dir = os.path.join(BUILD, "gen")
os.makedirs(gen_dir)
unsigned_apk = os.path.join(BUILD, "unsigned.apk")
subprocess.check_call([
    AAPT2, "link",
    "-I", ANDROID_JAR,
    "--manifest", os.path.join(PROJ, "AndroidManifest.xml"),
    "--java", gen_dir,
    "--min-sdk-version", "31",
    "--target-sdk-version", "36",
    "--auto-add-overlay",
    "-o", unsigned_apk,
    res_zip
])

# 3. Compile Java sources
java_files = []
for root_dir in [os.path.join(PROJ, "src"), gen_dir]:
    for dp, _, fn in os.walk(root_dir):
        for n in fn:
            if n.endswith(".java"):
                java_files.append(os.path.join(dp, n))

cls_dir = os.path.join(BUILD, "cls")
os.makedirs(cls_dir)
subprocess.check_call([JAVAC, "-encoding", "UTF-8", "--release", "11", "-cp", ANDROID_JAR, "-d", cls_dir] + java_files)

# 4. Dex with d8
class_files = []
for dp, _, fn in os.walk(cls_dir):
    for n in fn:
        if n.endswith(".class"):
            class_files.append(os.path.join(dp, n))
dex_dir = os.path.join(BUILD, "dex")
os.makedirs(dex_dir)
subprocess.check_call([JAVA, "-cp", D8_JAR, "com.android.tools.r8.D8", "--lib", ANDROID_JAR, "--min-api", "31", "--output", dex_dir] + class_files)

# 5. Add classes.dex to unsigned APK
with zipfile.ZipFile(unsigned_apk, "a", compression=zipfile.ZIP_STORED) as zf:
    zf.write(os.path.join(dex_dir, "classes.dex"), "classes.dex")

# 6. Zipalign
aligned_apk = os.path.join(BUILD, "aligned.apk")
subprocess.check_call([ZIPALIGN, "-f", "-p", "4", unsigned_apk, aligned_apk])

# 7. Sign using env-configured keystore
ks = os.environ.get("SAMVER_KEYSTORE", os.path.join(PROJ, "samver.jks"))
ks_pass = os.environ.get("SAMVER_KS_PASS", "")
key_alias = os.environ.get("SAMVER_KEY_ALIAS", "samver")
key_pass = os.environ.get("SAMVER_KEY_PASS", ks_pass)
out_apk = os.environ.get("SAMVER_OUT_APK", os.path.join(os.path.dirname(PROJ), "SamverTweaks.apk"))

if not ks_pass:
    print("ERROR: Set SAMVER_KS_PASS (and optionally SAMVER_KEYSTORE/SAMVER_KEY_ALIAS/SAMVER_KEY_PASS).", file=sys.stderr)
    sys.exit(1)

if not os.path.exists(ks):
    subprocess.check_call([
        KEYTOOL, "-genkeypair", "-v",
        "-keystore", ks,
        "-storepass", ks_pass,
        "-keypass", key_pass,
        "-alias", key_alias,
        "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
        "-dname", "CN=samver,O=SamverOS,C=IN"
    ])

subprocess.check_call([
    JAVA, "-jar", APKSIGNER_JAR, "sign",
    "--ks", ks, "--ks-pass", f"pass:{ks_pass}",
    "--ks-key-alias", key_alias, "--key-pass", f"pass:{key_pass}",
    "--out", out_apk, aligned_apk
])
subprocess.check_call([JAVA, "-jar", APKSIGNER_JAR, "verify", out_apk])
print(f"OK BUILT & SIGNED: {out_apk} ({os.path.getsize(out_apk)} bytes)")
