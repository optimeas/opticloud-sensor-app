# Writes app/src/main/assets/licenses.json: the license of every library the app ships, read from the resolved
# dependencies of the release build, and the license of this repository.
# Run from android/ after a change of the dependencies; it needs JAVA_HOME and a network:
#   python tools/generate-licenses.py
# With --check it only compares the list of libraries and versions with the file and changes nothing.
import concurrent.futures, glob, json, os, re, subprocess, sys, urllib.request, zipfile

OUTPUT = "app/src/main/assets/licenses.json"
APACHE = "Apache License 2.0"

# Group of the dependency: name shown, repository, tag for a version, license file, notice file, more license texts of
# code the library contains. Only permissive licenses may be added (see CLAUDE.md).
LIBRARIES = {
    "com.google.dagger": ("Dagger", "google/dagger", "dagger-{}", "LICENSE.txt", None, []),
    "com.google.guava": ("Guava ListenableFuture", "google/guava", "v31.1", "COPYING", None, []),
    "com.hivemq": ("HiveMQ MQTT Client", "hivemq/hivemq-mqtt-client", "v{}", "LICENSE", None, []),
    "io.netty": ("Netty", "netty/netty", "netty-{}", "LICENSE.txt", "NOTICE.txt", [
        "license/LICENSE.slf4j.txt", "license/LICENSE.jzlib.txt", "license/LICENSE.libdivsufsort.txt",
        "license/LICENSE.snappy.txt", "license/LICENSE.jctools.txt", "license/LICENSE.harmony.txt",
    ]),
    "io.reactivex.rxjava2": ("RxJava", "ReactiveX/RxJava", "v{}", "LICENSE", None, []),
    # The repository has no license file; the published library names the Apache License 2.0.
    "javax.inject": ("javax.inject", "javax-inject/javax-inject", None, None, None, []),
    "org.jctools": ("JCTools", "JCTools/JCTools", "v{}", "LICENSE", None, []),
    "org.jetbrains": ("JetBrains Java Annotations", "JetBrains/java-annotations", "{}", "LICENSE.txt", None, []),
    "org.jetbrains.kotlin": ("Kotlin Standard Library", "JetBrains/kotlin", "v{}", "license/LICENSE.txt", "license/NOTICE.txt", [
        "license/third_party/threetenbp_license.txt", "license/third_party/boost_LICENSE.txt",
    ]),
    "org.jetbrains.kotlinx:coroutines": ("kotlinx.coroutines", "Kotlin/kotlinx.coroutines", "{}", "LICENSE.txt", "license/NOTICE.txt", []),
    "org.jetbrains.kotlinx:serialization": ("kotlinx.serialization", "Kotlin/kotlinx.serialization", "v{}", "LICENSE.txt", "license/NOTICE.txt", []),
    "org.jspecify": ("JSpecify", "jspecify/jspecify", "v{}", "LICENSE", None, []),
    "org.reactivestreams": ("Reactive Streams", "reactive-streams/reactive-streams-jvm", "v{}", "LICENSE", None, []),
}


def resolved():
    """The shipped libraries as {key: set of versions}; AndroidX libraries are keyed by their group."""
    gradlew = os.path.abspath("gradlew.bat" if os.name == "nt" else "gradlew")
    tree = subprocess.run([gradlew, "-q", ":app:dependencies", "--configuration", "releaseRuntimeClasspath"],
                          capture_output=True, text=True, check=True).stdout
    found = {}
    for group, name, rest in re.findall(r"--- ([\w.-]+):([\w.-]+)(:?[^\n]*)", tree):
        version = re.sub(r"\s*\([*cn]\)|\s*\{.*\}", "", rest).split("->")[-1].strip(" :").split(":")[-1]
        if name.endswith("-bom"):
            continue
        if group == "org.jetbrains.kotlinx":
            group += ":" + name.split("-")[1]
        found.setdefault(group, set()).add(version)
    if not found:
        raise SystemExit("no dependencies found")
    return found


def versions(found, key):
    return ", ".join(sorted(found[key], key=lambda v: [int(n) for n in re.findall(r"\d+", v)]))


def fetch(repository, tag, path):
    with urllib.request.urlopen(f"https://raw.githubusercontent.com/{repository}/{tag}/{path}", timeout=30) as response:
        return response.read().decode("utf-8").strip("\r\n").replace("\r\n", "\n")


def androidx_license(group):
    """The license file inside a library of the group, if it holds one; all of AndroidX is under the Apache License."""
    for path in glob.glob(os.path.expanduser(f"~/.gradle/caches/modules-2/files-2.1/{group}/*/*/*/*.aar")):
        with zipfile.ZipFile(path) as archive:
            for name in archive.namelist():
                if name.endswith("/LICENSE.txt"):
                    return archive.read(name).decode("utf-8")
    return None


def kind(text):
    if "Apache License" in text:
        return APACHE
    if "MIT No Attribution" in text:
        return "MIT No Attribution"
    raise SystemExit("a license the script does not know; check it by hand:\n" + text[:300])


def library(found, key):
    name, repository, tag, license_file, notice_file, more = LIBRARIES[key]
    if license_file is None:
        repository_of_text, ref, license_file = "google/dagger", "dagger-2.42", "LICENSE.txt"
    else:
        repository_of_text, ref = repository, tag.format(max(found[key]))
    text = fetch(repository_of_text, ref, license_file)
    parts = [fetch(repository, ref, path) for path in more]
    return {
        "name": name,
        "url": f"https://github.com/{repository}",
        "version": versions(found, key),
        "license": kind(text),
        "notice": fetch(repository, ref, notice_file) if notice_file else None,
        "texts": [text] + parts,
    }


def main():
    found = resolved()
    androidx = sorted(key for key in found if key.startswith("androidx."))
    others = sorted(key for key in found if key not in androidx)
    unknown = [key for key in others if key not in LIBRARIES]
    if unknown:
        raise SystemExit(f"no license known for {', '.join(unknown)}; check it and add it to LIBRARIES")

    expected = {key: versions(found, key) for key in androidx} | {LIBRARIES[key][0]: versions(found, key) for key in others}
    if "--check" in sys.argv:
        with open(OUTPUT, encoding="utf-8") as file:
            listed = {entry["name"]: entry["version"] for entry in json.load(file)["libraries"]}
        if listed != expected:
            raise SystemExit(f"{OUTPUT} is out of date: {sorted(set(listed.items()) ^ set(expected.items()))}")
        print(f"{len(listed)} libraries, up to date")
        return

    licenses = {key: androidx_license(key) for key in androidx}
    common = next(text for text in licenses.values() if text)
    libraries = [{
        "name": key,
        "url": "https://developer.android.com/jetpack/androidx",
        "version": expected[key],
        "license": kind(licenses[key] or common),
        "notice": None,
        "texts": [(licenses[key] or common).strip("\r\n").replace("\r\n", "\n")],
    } for key in androidx]
    with concurrent.futures.ThreadPoolExecutor(8) as pool:
        libraries += pool.map(lambda key: library(found, key), others)

    # Many libraries share one text: each text is stored once, the libraries name it by its index.
    texts = []
    for entry in libraries:
        for text in entry["texts"]:
            if text not in texts:
                texts.append(text)
        entry["texts"] = list(dict.fromkeys(texts.index(text) for text in entry["texts"]))
    libraries.sort(key=lambda entry: entry["name"].lower())
    with open("../LICENSE", encoding="utf-8") as file:
        app = file.read().strip()
    with open(OUTPUT, "w", encoding="utf-8", newline="\n") as file:
        json.dump({"app": app, "libraries": libraries, "texts": texts}, file, indent=1, ensure_ascii=False)
        file.write("\n")
    print(f"{len(libraries)} libraries, {len(texts)} texts")


main()
