#!/bin/sh
# 从源码依次构建每个 Minecraft 目标，再构建独立扩展 JAR，把三个小型基础扩展
# 注入核心 JAR，最后收集其余外置扩展到 dist/。
# JAVA_HOME 用于选择 JDK 25；CER_MAVEN 可指定 PATH 之外的 Maven 可执行文件。
# 额外参数会原样传给 Maven，例如：./build-all.sh -o -Dmaven.repo.local=/path/to/repository
set -eu

cer_project=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
# 打包与 CI 校验共用模块清单。每行输出产物名称和源码目录，以 | 分隔。
cer_list_extension_modules() {
    python3 - "$cer_project/extensions-build/pom.xml" <<'PY_MODULES'
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

pom = Path(sys.argv[1])
tree = ET.parse(pom).getroot()
modules = tree.findall("./{*}modules/{*}module")
for profile in tree.findall("./{*}profiles/{*}profile"):
    required = profile.findtext("./{*}activation/{*}file/{*}exists")
    if required and (pom.parent / required.strip()).is_file():
        modules.extend(profile.findall("./{*}modules/{*}module"))
for node in modules:
    module = node.text.strip()
    artifact = "web" if module == "cer-web-plugin" else module
    print(f"{artifact}|{module}")
PY_MODULES
}

if [ "${1:-}" = "--list-extensions" ]; then
    cer_list_extension_modules
    exit 0
fi

cer_maven=${CER_MAVEN:-mvn}
if ! command -v "$cer_maven" >/dev/null 2>&1; then
    printf 'Maven not found: %s. Set CER_MAVEN to its executable path.\n' "$cer_maven" >&2
    exit 1
fi
cer_java=${JAVA_HOME:+$JAVA_HOME/bin/java}
if [ -z "$cer_java" ] || [ ! -x "$cer_java" ]; then
    cer_java=$(command -v java || true)
fi
if [ -z "$cer_java" ] || [ ! -x "$cer_java" ]; then
    printf 'Java not found. Use ./build.sh or set JAVA_HOME to Homebrew JDK 25.\n' >&2
    exit 1
fi
cer_java_version=$("$cer_java" -version 2>&1 |
    awk -F'"' '/version/ {print $2; exit}')
case "$cer_java_version" in
    25.*) ;;
    *)
        printf 'JDK 25 required, found %s. Use ./build.sh or set JAVA_HOME=/opt/homebrew/opt/openjdk@25.\n' \
            "${cer_java_version:-unknown}" >&2
        exit 1
        ;;
esac
cer_jar_tool=$(dirname "$cer_java")/jar
if [ ! -x "$cer_jar_tool" ]; then
    printf 'JDK jar tool not found next to Java: %s\n' "$cer_jar_tool" >&2
    exit 1
fi

cer_stage=$(mktemp -d "${TMPDIR:-/tmp}/cer-build-all.XXXXXX")
cer_version=
trap 'rm -rf "$cer_stage"' 0
trap 'exit 1' HUP INT TERM

for cer_label in 1.21-1.21.11 26.1 26.2 26.3 26.4.1; do
    printf '\nBuilding Minecraft %s...\n' "$cer_label"
    JAVA_HOME=${JAVA_HOME:-"$(dirname "$(dirname "$cer_java")")"} \
        "$cer_maven" -B -ntp -f "$cer_project/pom.xml" "$@" -P"mc-$cer_label" clean install

    cer_jar=
    for cer_candidate in "$cer_project"/target/CraftEngineRecipe-*-mc"$cer_label".jar; do
        [ -f "$cer_candidate" ] || continue
        if [ -n "$cer_jar" ]; then
            printf 'More than one release JAR found for Minecraft %s.\n' "$cer_label" >&2
            exit 1
        fi
        cer_jar=$cer_candidate
    done
    if [ -z "$cer_jar" ]; then
        printf 'Release JAR missing for Minecraft %s.\n' "$cer_label" >&2
        exit 1
    fi
    if [ -z "$cer_version" ]; then
        cer_jar_name=$(basename -- "$cer_jar")
        cer_version=${cer_jar_name#CraftEngineRecipe-}
        cer_version=${cer_version%-mc*}
    fi
    case "$cer_label" in
        1.21-*) cer_target_java=21; cer_menu_backend=if ;;
        *) cer_target_java=25; cer_menu_backend=invui ;;
    esac
    python3 "$cer_project/scripts/verify-jar-java-version.py" --java "$cer_target_java" \
        --menu-backend "$cer_menu_backend" "$cer_jar"
    cp "$cer_jar" "$cer_stage/"

    # 最早的原生表单 API 缺少现代关闭方法，必须单独覆盖，避免只在新版 API 上通过。
    case "$cer_label" in
        1.21-*)
            printf '\nChecking Paper 1.21.7 Dialog API compatibility...\n'
            JAVA_HOME=${JAVA_HOME:-"$(dirname "$(dirname "$cer_java")")"} \
                "$cer_maven" -B -ntp -f "$cer_project/pom.xml" "$@" -P"mc-$cer_label" \
                -Dpaper.version=1.21.7-R0.1-20250716.201120-28 \
                -Dtest=PaperDialogFormBackendTest,PlatformBoundaryTest clean test
            ;;
    esac
done

# 扩展只依赖稳定的 CER API。核心安装到本地仓库后，独立 reactor 按各扩展
# 自己的版本号打包，不要求所有扩展同步发布。
printf '\nBuilding extension JARs...\n'
JAVA_HOME=${JAVA_HOME:-"$(dirname "$(dirname "$cer_java")")"} \
    "$cer_maven" -B -ntp -f "$cer_project/extensions-build/pom.xml" "$@" clean package

# 每个模块独立发现唯一产物，避免把某个扩展的修订号套用到其他模块。
cer_find_extension_jar() {
    cer_search_module=$1
    cer_search_directory=$2
    cer_search_result=
    for cer_search_candidate in "$cer_search_directory"/cer-ext-"$cer_search_module"_v*.jar; do
        [ -f "$cer_search_candidate" ] || continue
        if [ -n "$cer_search_result" ]; then
            printf 'More than one extension JAR found for %s.\n' "$cer_search_module" >&2
            return 1
        fi
        cer_search_result=$cer_search_candidate
    done
    if [ -z "$cer_search_result" ]; then
        printf 'Extension JAR missing for %s in %s.\n' "$cer_search_module" "$cer_search_directory" >&2
        return 1
    fi
    printf '%s\n' "$cer_search_result"
}

mkdir -p "$cer_stage/extensions"
cer_list_extension_modules > "$cer_stage/extension-modules.txt"

while IFS='|' read -r cer_extension cer_module_dir; do
    cer_extension_jar=$(cer_find_extension_jar "$cer_extension" \
        "$cer_project/extensions-build/$cer_module_dir/target")
    cp "$cer_extension_jar" "$cer_stage/extensions/"
done < "$cer_stage/extension-modules.txt"

# 核心 JAR 内嵌三个小型基础扩展。首次运行创建 extensions/ 时再由插件释放。
# 发布目录仍完整收集全部扩展，便于服主单独升级或重新安装内置来源。
printf '\nEmbedding bundled extension JARs...\n'
cer_embedded_root="$cer_stage/.embedded-extensions"
mkdir -p "$cer_embedded_root/META-INF/cer-embedded-extensions"
cer_embedded_index="$cer_embedded_root/META-INF/cer-embedded-extensions/index.txt"
: > "$cer_embedded_index"
for cer_extension in craftengine craftengine-cultivation minecraft-cultivation; do
    cer_extension_jar=$(cer_find_extension_jar "$cer_extension" "$cer_stage/extensions")
    cer_extension_file=$(basename -- "$cer_extension_jar")
    cp "$cer_extension_jar" "$cer_embedded_root/META-INF/cer-embedded-extensions/"
    printf '%s\n' "$cer_extension_file" >> "$cer_embedded_index"
done
for cer_jar in "$cer_stage"/*.jar; do
    "$cer_jar_tool" --update --file "$cer_jar" \
        -C "$cer_embedded_root" META-INF/cer-embedded-extensions
    case "$cer_jar" in
        *-mc1.21-*.jar) cer_target_java=21; cer_menu_backend=if ;;
        *) cer_target_java=25; cer_menu_backend=invui ;;
    esac
    python3 "$cer_project/scripts/verify-jar-java-version.py" --java "$cer_target_java" \
        --menu-backend "$cer_menu_backend" "$cer_jar"
    while IFS= read -r cer_extension_file; do
        cer_resource="META-INF/cer-embedded-extensions/$cer_extension_file"
        if ! "$cer_jar_tool" --list --file "$cer_jar" | grep -Fxq "$cer_resource"; then
            printf 'Embedded extension missing from %s: %s\n' "$cer_jar" "$cer_resource" >&2
            exit 1
        fi
    done < "$cer_embedded_index"
done

# 只有所有目标均构建并通过校验后才发布收集的产物。
mkdir -p "$cer_project/dist" "$cer_project/dist/extensions"
find "$cer_project/dist" -maxdepth 1 -type f -name 'CraftEngineRecipe-*.jar' -delete
find "$cer_project/dist/extensions" -maxdepth 1 -type f -name '*.jar' -delete
for cer_jar in "$cer_stage"/*.jar; do
    cp "$cer_jar" "$cer_project/dist/"
    printf 'Built: %s/dist/%s\n' "$cer_project" "$(basename -- "$cer_jar")"
done
for cer_extension_jar in "$cer_stage"/extensions/*.jar; do
    cp "$cer_extension_jar" "$cer_project/dist/extensions/"
    printf 'Built: %s/dist/extensions/%s\n' "$cer_project" "$(basename -- "$cer_extension_jar")"
done
