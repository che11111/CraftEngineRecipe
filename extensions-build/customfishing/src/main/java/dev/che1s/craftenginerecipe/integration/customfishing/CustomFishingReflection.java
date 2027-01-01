package dev.che1s.craftenginerecipe.integration.customfishing;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** 通过反射访问 CustomFishing，避免扩展在类加载时静态链接其类型。 */
final class CustomFishingReflection {
    private final ClassLoader loader;
    private final Map<String, Optional<Class<?>>> classes = new ConcurrentHashMap<>();
    private final Map<Call, Optional<Method>> methods = new ConcurrentHashMap<>();

    CustomFishingReflection(ClassLoader loader) {
        this.loader = loader;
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
            throw new IllegalStateException("CustomFishing " + name + " failed",
                    failure.getCause() == null ? failure : failure.getCause());
        } catch (ReflectiveOperationException | RuntimeException failure) {
            throw new IllegalStateException("Cannot call CustomFishing " + name, failure);
        }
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
