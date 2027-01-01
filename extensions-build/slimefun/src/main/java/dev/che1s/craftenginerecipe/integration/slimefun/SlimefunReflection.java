package dev.che1s.craftenginerecipe.integration.slimefun;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** 将 Slimefun 可选依赖限制在反射边界内，扩展类不会进入 CER 的公开方法签名。 */
final class SlimefunReflection {
    private final ClassLoader loader;
    private final Map<String, Optional<Class<?>>> classes = new ConcurrentHashMap<>();
    private final Map<Call, Optional<Method>> methods = new ConcurrentHashMap<>();

    SlimefunReflection(ClassLoader loader) {
        this.loader = loader;
    }

    SlimefunReflection(ClassLoader loader, Map<String, Class<?>> bindings) {
        this(loader);
        bindings.forEach((name, type) -> this.classes.put(name, Optional.of(type)));
    }

    Class<?> type(String name) {
        return this.classes.computeIfAbsent(name, key -> {
            try {
                return Optional.of(Class.forName(key, false, this.loader));
            } catch (ClassNotFoundException | LinkageError absent) {
                return Optional.empty();
            }
        }).orElse(null);
    }

    Object call(Object receiver, String name, Object... arguments) {
        if (receiver == null) return null;
        Method method = method(receiver, name, arguments);
        if (method == null) return null;
        try {
            Object instance = receiver instanceof Class<?> ? null : receiver;
            if (!method.canAccess(instance)) method.trySetAccessible();
            return method.invoke(instance, arguments);
        } catch (InvocationTargetException failure) {
            throw new IllegalStateException("Slimefun " + name + " failed", failure.getCause());
        } catch (ReflectiveOperationException | RuntimeException failure) {
            throw new IllegalStateException("Cannot call Slimefun " + name, failure);
        }
    }

    boolean supports(Object receiver, String name, Object... arguments) {
        return receiver != null && method(receiver, name, arguments) != null;
    }

    private Method method(Object receiver, String name, Object[] arguments) {
        Class<?> type = receiver instanceof Class<?> value ? value : receiver.getClass();
        Call key = new Call(type, name, Arrays.stream(arguments)
                .map(argument -> argument == null ? Void.class : argument.getClass()).toList());
        return this.methods.computeIfAbsent(key, ignored -> Arrays.stream(type.getMethods())
                .filter(method -> method.getName().equals(name)
                        && compatible(method.getParameterTypes(), arguments))
                .findFirst()).orElse(null);
    }

    private static boolean compatible(Class<?>[] parameters, Object[] arguments) {
        if (parameters.length != arguments.length) return false;
        for (int index = 0; index < parameters.length; index++) {
            if (arguments[index] == null) {
                if (parameters[index].isPrimitive()) return false;
            } else if (!boxed(parameters[index]).isInstance(arguments[index])) {
                return false;
            }
        }
        return true;
    }

    private static Class<?> boxed(Class<?> type) {
        if (!type.isPrimitive()) return type;
        if (type == boolean.class) return Boolean.class;
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == double.class) return Double.class;
        if (type == float.class) return Float.class;
        if (type == short.class) return Short.class;
        if (type == byte.class) return Byte.class;
        if (type == char.class) return Character.class;
        return Void.class;
    }

    private record Call(Class<?> type, String name, List<Class<?>> arguments) {
    }
}
