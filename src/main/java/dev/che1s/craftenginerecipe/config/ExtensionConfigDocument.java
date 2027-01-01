package dev.che1s.craftenginerecipe.config;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.*;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Path;
import java.util.*;

/** 表单只接收脱敏后的原文。复原敏感值时同时检查键路径，防止复制、移动或误删。 */
public final class ExtensionConfigDocument {
    private record Value(List<Object> path, int start, int end) {}
    private record Hidden(String token, String source, boolean addedSpace) {}
    private static final int PAGE_LENGTH = 3000;
    public static final int INPUT_LIMIT = 8192;

    final Path file;
    final String original;
    private final Map<List<Object>, Hidden> hidden = new HashMap<>();
    private final List<String> pages = new ArrayList<>();
    private final String newline;

    ExtensionConfigDocument(Path file, String original, boolean chat) throws IOException {
        this.file = file;
        this.original = original;
        this.newline = original.contains("\r\n") ? "\r\n" : original.contains("\r") ? "\r" : "\n";
        StringBuilder visible = new StringBuilder(original);
        for (Value value : protectedValues(original)) {
            String token = "CER_HIDDEN_" + UUID.randomUUID().toString().replace("-", "");
            boolean leadingSpace = value.start == value.end && value.start > 0 && original.charAt(value.start - 1) == ':';
            hidden.put(value.path, new Hidden(token, original.substring(value.start, value.end), leadingSpace));
            visible.replace(value.start, value.end, (leadingSpace ? " " : "") + token);
        }
        // 每页保留完整行与行尾，超长单行只在合法的字符边界切分。
        for (int start = 0; start < visible.length();) {
            int end = Math.min(start + (chat ? 220 : PAGE_LENGTH), visible.length());
            if (chat) {
                // 聊天中预填带引号的单行文本，转义后也要给管理员留下输入空间。
                while (new com.google.gson.JsonPrimitive(visible.substring(start, end)).toString().length() > 230) end--;
            }
            if (end < visible.length()) {
                int line = visible.lastIndexOf("\n", end - 1);
                if (line >= start) end = line + 1;
                else if (Character.isLowSurrogate(visible.charAt(end)) || visible.charAt(end - 1) == '\r') end--;
            }
            pages.add(visible.substring(start, end));
            start = end;
        }
        if (pages.isEmpty()) pages.add("");
    }

    public int pageCount() { return pages.size(); }

    public String page(int index) { return normalize(pages.get(index)); }

    public void edit(int index, String input) throws IOException {
        if (input == null || input.length() > INPUT_LIMIT) throw new IOException();
        String normalized = normalize(input);
        if (!normalized.equals(page(index))) pages.set(index, normalized.replace("\n", newline));
    }

    String submitted() throws IOException {
        String masked = String.join("", pages);
        StringBuilder restored = new StringBuilder(masked);
        Set<List<Object>> seen = new HashSet<>();
        for (Value value : protectedValues(masked)) {
            Hidden saved = hidden.get(value.path);
            if (saved == null || !masked.substring(value.start, value.end).equals(saved.token)) throw new ProtectedField();
            int start = value.start;
            if (saved.addedSpace && start > 0 && masked.charAt(start - 1) == ' ') start--;
            restored.replace(start, value.end, saved.source);
            seen.add(value.path);
        }
        if (!seen.equals(hidden.keySet())) throw new ProtectedField();
        String result = restored.toString();
        for (Hidden value : hidden.values()) if (result.contains(value.token)) throw new ProtectedField();
        protectedValues(result);
        return result;
    }

    public static final class ProtectedField extends IOException {}
    public static final class InvalidYaml extends IOException {}

    private static String normalize(String value) { return value.replace("\r\n", "\n").replace('\r', '\n'); }

    private static List<Value> protectedValues(String text) throws IOException {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        Yaml yaml = new Yaml(new SafeConstructor(options));
        try {
            Object loaded = yaml.load(text);
            Node root = yaml.compose(new StringReader(text));
            if (root == null) return List.of();
            if (!(loaded instanceof Map<?, ?>) || !(root instanceof MappingNode)) throw new InvalidYaml();
            List<Value> values = new ArrayList<>();
            collect(root, new ArrayList<>(), values, text, Collections.newSetFromMap(new IdentityHashMap<>()),
                    Collections.newSetFromMap(new IdentityHashMap<>()));
            values.sort(Comparator.comparingInt(Value::start).reversed());
            return values;
        } catch (YAMLException | IllegalArgumentException problem) {
            // YAML 异常包含出错行的完整原文，不传给玩家或日志。
            throw new InvalidYaml();
        }
    }

    private static void collect(Node node, List<Object> path, List<Value> values, String text, Set<Node> active, Set<Node> visited)
            throws IOException {
        if (active.contains(node)) throw new InvalidYaml();
        if (!visited.add(node)) return;
        active.add(node);
        if (node instanceof MappingNode map) {
            Set<String> keys = new HashSet<>();
            for (NodeTuple tuple : map.getValue()) {
                if (!(tuple.getKeyNode() instanceof ScalarNode key) || !keys.add(key.getValue())) throw new InvalidYaml();
                path.add(key.getValue());
                Node value = tuple.getValueNode();
                if (sensitive(key.getValue())) {
                    // 别名的坐标指向锚点定义，不能用来替换当前字段。
                    if (value.getAnchor() != null || active.stream().anyMatch(parent -> parent.getAnchor() != null)) throw new ProtectedField();
                    int start = text.offsetByCodePoints(0, value.getStartMark().getIndex());
                    int end = text.offsetByCodePoints(0, value.getEndMark().getIndex());
                    while (end > start && (text.charAt(end - 1) == '\n' || text.charAt(end - 1) == '\r')) end--;
                    values.add(new Value(List.copyOf(path), start, end));
                } else collect(value, path, values, text, active, visited);
                path.remove(path.size() - 1);
            }
        } else if (node instanceof SequenceNode sequence) {
            for (int i = 0; i < sequence.getValue().size(); i++) {
                path.add(i);
                collect(sequence.getValue().get(i), path, values, text, active, visited);
                path.remove(path.size() - 1);
            }
        }
        active.remove(node);
    }

    private static boolean sensitive(String key) {
        String name = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return List.of("password", "passwd", "passphrase", "secret", "token", "apikey", "accesskey",
                "privatekey", "credential", "credentials").stream().anyMatch(name::contains);
    }
}
