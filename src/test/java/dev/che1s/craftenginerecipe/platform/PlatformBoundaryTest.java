package dev.che1s.craftenginerecipe.platform;

import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** 检查实际编译依赖，阻止第三方界面类型与版本实现重新进入公共业务。 */
class PlatformBoundaryTest {
    private static final String ROOT = "dev/che1s/craftenginerecipe/";
    private static final String PLATFORM = ROOT + "platform/";
    private static final List<String> VERSION_LIBRARIES = List.of(
            "xyz/xenondevs/invui/", "com/github/stefvanschie/inventoryframework/", "io/papermc/paper/dialog/",
            "io/papermc/paper/registry/data/dialog/", "org/bukkit/craftbukkit/", "net/minecraft/");

    @Test
    void sharedCodeDoesNotLinkPlatformLibrariesOrImplementations() throws Exception {
        Path classes = Path.of(Platform.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path sources = Path.of("src/main/java");
        List<String> violations = new ArrayList<>();
        try (var paths = Files.walk(classes.resolve(ROOT))) {
            for (Path file : paths.filter(path -> path.toString().endsWith(".class")).toList()) {
                String name = classes.relativize(file).toString().replace('\\', '/');
                int nested = name.indexOf('$');
                String source = (nested < 0 ? name.substring(0, name.length() - 6) : name.substring(0, nested)) + ".java";
                boolean shared = Files.isRegularFile(sources.resolve(source));
                boolean business = !name.startsWith(PLATFORM);
                if (!shared && !business) continue;
                References references = references(file);
                for (String symbol : references.symbols()) {
                    String normalized = symbol.replace('.', '/');
                    for (String library : VERSION_LIBRARIES) {
                        if (normalized.contains(library) && !optionalDialogProbe(name, symbol, library)) {
                            violations.add(name + " -> " + symbol);
                            break;
                        }
                    }
                    if (business && (normalized.contains(PLATFORM + "internal/")
                            || normalized.contains(PLATFORM + "PlatformProvider")
                            || normalized.contains(PLATFORM + "menu/PlatformMenuBackend")
                            || normalized.contains(PLATFORM + "form/LegacyFormBackend")
                            || normalized.contains(PLATFORM + "form/PaperDialogFormBackend")
                            || normalized.contains(PLATFORM + "form/SessionFormBackend")
                            || normalized.contains(PLATFORM + "form/ModernFormBackend"))) {
                        violations.add(name + " -> " + symbol);
                    }
                }
                if (business) {
                    for (MethodReference method : references.methods()) {
                        if (versionMethod(method)) violations.add(name + " -> " + method);
                    }
                    for (String symbol : references.symbols()) {
                        if (Set.of("org.bukkit.inventory.TransmuteRecipe", "io.papermc.paper.threadedregions.RegionizedServer", "getTrimPattern",
                                "setItemModel", "getItemModel", "hasItemModel").contains(symbol)) {
                            violations.add(name + " -> 版本能力探测 " + symbol);
                        }
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), () -> String.join("\n", violations));
    }

    /** 只允许隔离桥探测公开类名；描述符、类引用和方法引用仍必须通过检查。 */
    private static boolean optionalDialogProbe(String owner, String symbol, String library) {
        String bridge = PLATFORM + "form/PaperDialogFormBackend";
        return (owner.equals(bridge + ".class") || owner.startsWith(bridge + "$"))
                && (library.equals("io/papermc/paper/dialog/")
                || library.equals("io/papermc/paper/registry/data/dialog/"))
                && symbol.matches("io\\.papermc\\.paper\\.(?:dialog|registry\\.data\\.dialog)\\.[A-Za-z0-9_.$]+");
    }

    @Test
    void sourceSetImplementationsStayInsideThePlatformBoundary() throws IOException {
        List<String> violations = new ArrayList<>();
        for (String directory : List.of("src/legacy/java", "src/modern/java")) {
            Path root = Path.of(directory);
            try (var paths = Files.walk(root)) {
                for (Path file : paths.filter(path -> path.toString().endsWith(".java")).toList()) {
                    String name = root.relativize(file).toString().replace('\\', '/');
                    if (!name.startsWith(PLATFORM) || !java.util.regex.Pattern.compile(
                            "(?m)^package dev\\.che1s\\.craftenginerecipe\\.platform(?:\\.\\w+)*;")
                            .matcher(Files.readString(file)).find()) violations.add(file.toString());
                }
            }
        }
        assertTrue(violations.isEmpty(), () -> "平台实现必须留在 platform 包内：\n" + String.join("\n", violations));
    }

    private static boolean versionMethod(MethodReference method) {
        return (method.owner().equals("org/bukkit/Bukkit") && method.name().equals("isGlobalTickThread"))
                || (method.owner().equals("org/bukkit/inventory/meta/ItemMeta")
                && Set.of("setItemModel", "getItemModel", "hasItemModel").contains(method.name()))
                || (method.owner().equals("org/bukkit/inventory/SmithingTrimRecipe")
                && method.name().equals("getTrimPattern"));
    }

    /** 直接读取常量池，覆盖普通调用、方法引用、描述符和反射类名字符串。 */
    private static References references(Path file) throws IOException {
        try (var input = new DataInputStream(Files.newInputStream(file))) {
            if (input.readInt() != 0xCAFEBABE) throw new IOException("无效类文件：" + file);
            input.readUnsignedShort();
            input.readUnsignedShort();
            int size = input.readUnsignedShort();
            String[] text = new String[size];
            int[] classes = new int[size];
            int[] names = new int[size];
            int[] owners = new int[size];
            int[] signatures = new int[size];
            for (int i = 1; i < size; i++) {
                switch (input.readUnsignedByte()) {
                    case 1 -> text[i] = input.readUTF();
                    case 3, 4 -> input.skipNBytes(4);
                    case 5, 6 -> { input.skipNBytes(8); i++; }
                    case 7 -> classes[i] = input.readUnsignedShort();
                    case 8, 16, 19, 20 -> input.skipNBytes(2);
                    case 9, 17, 18 -> input.skipNBytes(4);
                    case 10, 11 -> {
                        owners[i] = input.readUnsignedShort();
                        signatures[i] = input.readUnsignedShort();
                    }
                    case 12 -> { names[i] = input.readUnsignedShort(); input.skipNBytes(2); }
                    case 15 -> input.skipNBytes(3);
                    default -> throw new IOException("未知常量池条目：" + file);
                }
            }
            List<String> symbols = new ArrayList<>();
            List<MethodReference> methods = new ArrayList<>();
            for (int i = 1; i < size; i++) {
                if (text[i] != null) symbols.add(text[i]);
                if (owners[i] != 0) methods.add(new MethodReference(text[classes[owners[i]]], text[names[signatures[i]]]));
            }
            return new References(symbols, methods);
        }
    }

    private record MethodReference(String owner, String name) { }
    private record References(List<String> symbols, List<MethodReference> methods) { }
}
