package dev.che1s.craftenginerecipe.platform.internal;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** 只探测公开 API，不访问服务端实例或触发可选类的初始化。 */
final class RuntimeApi {
    private RuntimeApi() { }

    static Class<?> optionalClass(String name, ClassLoader loader) {
        try {
            return Class.forName(name, false, loader);
        } catch (ClassNotFoundException absent) {
            return null;
        }
    }

    static Method optionalMethod(Class<?> owner, String name, Class<?>... arguments) {
        if (owner == null) return null;
        try {
            return owner.getMethod(name, arguments);
        } catch (NoSuchMethodException absent) {
            return null;
        }
    }

    static Object invoke(Method method, Object receiver, Object... arguments) {
        if (method == null) return null;
        try {
            return method.invoke(receiver, arguments);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("Cannot access public platform API " + method.getName(), error);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error fatal) throw fatal;
            throw new IllegalStateException("Cannot invoke platform API " + method.getName(), cause);
        }
    }
}
