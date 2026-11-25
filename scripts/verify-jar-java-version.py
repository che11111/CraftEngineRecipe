#!/usr/bin/env python3
"""校验发行包及内嵌扩展的类文件版本，避免高版本依赖混入旧版构建。"""

import argparse
import io
from pathlib import Path
import struct
import sys
import zipfile


def incompatible_classes(contents, java_version, prefix=""):
    errors = []
    with zipfile.ZipFile(contents) as archive:
        for entry in archive.infolist():
            if entry.is_dir():
                continue
            name = entry.filename
            # 当前JVM不会加载高于自身版本的多版本JAR条目。
            if name.startswith("META-INF/versions/"):
                parts = name.split("/", 3)
                if len(parts) > 3 and parts[2].isdigit() and int(parts[2]) > java_version:
                    continue
            if name.endswith(".class"):
                with archive.open(entry) as stream:
                    header = stream.read(8)
                if len(header) != 8 or header[:4] != b"\xca\xfe\xba\xbe":
                    errors.append(f"{prefix}{name}: 无效类文件")
                    continue
                major = struct.unpack(">H", header[6:8])[0]
                if major > java_version + 44:
                    errors.append(f"{prefix}{name}: Java {major - 44} > Java {java_version}")
            elif name.endswith(".jar"):
                errors.extend(incompatible_classes(io.BytesIO(archive.read(entry)), java_version,
                                                   f"{prefix}{name}!/"))
    return errors


def menu_backend_errors(jar, backend):
    errors = []
    with zipfile.ZipFile(jar) as archive:
        names = set(archive.namelist())
        try:
            manifest = archive.read("META-INF/MANIFEST.MF").decode("utf-8").replace("\r\n", "\n")
        except KeyError:
            return ["缺少 META-INF/MANIFEST.MF"]
        manifest = manifest.replace("\n ", "")
        attributes = dict(line.split(": ", 1) for line in manifest.splitlines() if ": " in line)
        expected_namespace = "spigot" if backend == "if" else "mojang"
        if attributes.get("paperweight-mappings-namespace") != expected_namespace:
            errors.append(f"{backend} 后端的映射声明应为 {expected_namespace}")
        library = attributes.get("CraftEngineRecipe-Menu-Library", "")
        prefix = "dev/che1s/craftenginerecipe/libs/"
        if backend == "if":
            if not library.startswith("InventoryFramework "):
                errors.append("缺少 InventoryFramework 菜单库声明")
            if "dev/che1s/craftenginerecipe/platform/form/PaperDialogFormBackend.class" not in names:
                errors.append("缺少按能力启用的 Paper Dialog 表单适配")
            for window in ("ChestGui", "CraftingTableGui", "FurnaceGui", "BrewingStandGui",
                           "ModernSmithingTableGui", "StonecutterGui"):
                if f"{prefix}inventoryframework/gui/type/{window}.class" not in names:
                    errors.append(f"缺少 IF 原生窗口：{window}")
            for version in ("v1_21_0", "v1_21_1", "v1_21_2_3", "v1_21_4", "v1_21_5", "v1_21_6_8",
                            "v1_21_9_10", "v1_21_11"):
                if not any(name.startswith(f"{prefix}inventoryframework/nms/{version}/")
                           and name.endswith(".class") for name in names):
                    errors.append(f"缺少 IF 版本桥：{version}")
            if not any(name.startswith("fonts/") and name.endswith(".csv") for name in names):
                errors.append("缺少 IF 字体资源")
            if any(name.startswith(f"{prefix}invui/") for name in names):
                errors.append("旧版 IF 构建混入 InvUI")
        else:
            if not library.startswith("InvUI ") or f"{prefix}invui/window/Window.class" not in names:
                errors.append("缺少 InvUI 菜单库或声明")
            if any(name.startswith(f"{prefix}inventoryframework/") for name in names):
                errors.append("现代 InvUI 构建混入 IF")
    return errors


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", type=int, required=True)
    parser.add_argument("--menu-backend", choices=("if", "invui"))
    parser.add_argument("jar", type=Path)
    args = parser.parse_args()
    errors = incompatible_classes(args.jar, args.java)
    if args.menu_backend:
        errors.extend(menu_backend_errors(args.jar, args.menu_backend))
    if errors:
        print(f"发行包检查失败：{args.jar}，共 {len(errors)} 个问题。", file=sys.stderr)
        for error in errors[:20]:
            print(error, file=sys.stderr)
        return 1
    print(f"发行包检查通过：{args.jar.name}（Java {args.java}）")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
