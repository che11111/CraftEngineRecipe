package dev.che1s.craftenginerecipe.compat;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Objects;

/**
 * CraftEngine 不稳定 API 的集中适配入口。
 *
 * <p>配方选择器在 26.8/26.9 中是 {@code IngredientElement}，从 26.10 起改为
 * {@code ItemSelector}。这里只按公开能力探测，不直接加载任一新旧实现类，因此同一份
 * 插件可以运行在多个 CraftEngine 版本上。</p>
 */
public final class CraftEngineCompatibility {
    private static final ClassValue<SelectorAccessor> SELECTOR_ACCESSORS = new ClassValue<>() {
        @Override
        protected SelectorAccessor computeValue(Class<?> type) {
            Method id = selectorMethod(type, "id");
            if (id != null) return new SelectorAccessor(SelectorKind.ITEM, id);
            Method tag = selectorMethod(type, "tag");
            if (tag != null) return new SelectorAccessor(SelectorKind.TAG, tag);
            return SelectorAccessor.unknown();
        }
    };

    private CraftEngineCompatibility() {
    }

    public static SelectorValue selector(Object element) {
        if (element == null) return new SelectorValue(SelectorKind.UNKNOWN, "null");
        return SELECTOR_ACCESSORS.get(element.getClass()).read(element);
    }

    private static Method selectorMethod(Class<?> type, String name) {
        try {
            Method method = type.getMethod(name);
            if (method.getParameterCount() != 0 || Modifier.isStatic(method.getModifiers())) return null;
            return method;
        } catch (NoSuchMethodException absent) {
            return null;
        }
    }

    public enum SelectorKind {
        ITEM,
        TAG,
        UNKNOWN
    }

    public record SelectorValue(SelectorKind kind, String value) {
        public SelectorValue {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(value, "value");
        }

        public String displayText() {
            return kind == SelectorKind.TAG ? "#" + value : value;
        }
    }

    private record SelectorAccessor(SelectorKind kind, Method method) {
        private static SelectorAccessor unknown() {
            return new SelectorAccessor(SelectorKind.UNKNOWN, null);
        }

        private SelectorValue read(Object element) {
            if (method == null) return new SelectorValue(SelectorKind.UNKNOWN, String.valueOf(element));
            try {
                return new SelectorValue(kind, String.valueOf(method.invoke(element)));
            } catch (IllegalAccessException error) {
                throw new IllegalStateException("Cannot access CraftEngine selector method " + method, error);
            } catch (InvocationTargetException error) {
                Throwable cause = error.getCause();
                if (cause instanceof RuntimeException runtime) throw runtime;
                if (cause instanceof Error fatal) throw fatal;
                throw new IllegalStateException("Cannot invoke CraftEngine selector method " + method, cause);
            }
        }
    }
}
