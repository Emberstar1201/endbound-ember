package com.emberstar.endbounember.compat;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Optional reflective bridge to the Iris 1.21.1 public API. */
public final class IrisCompat {
    private static final IrisAccess IRIS = IrisAccess.load();

    private IrisCompat() {
    }

    /** Returns whether Iris currently has a shader pack enabled. */
    public static boolean isShaderPackInUse() {
        return IRIS != null && IRIS.isShaderPackInUse();
    }

    /** Returns whether Iris is currently drawing a shader-pack shadow-map pass. */
    public static boolean isRenderingShadowPass() {
        return IRIS != null && IRIS.isShaderPackInUse() && IRIS.isRenderingShadowPass();
    }

    private static final class IrisAccess {
        private final Object api;
        private final Method shaderPackMethod;
        private final Method shadowPassMethod;

        private IrisAccess(Object api, Method shaderPackMethod, Method shadowPassMethod) {
            this.api = api;
            this.shaderPackMethod = shaderPackMethod;
            this.shadowPassMethod = shadowPassMethod;
        }

        private static IrisAccess load() {
            try {
                Class<?> apiClass = Class.forName(
                        "net.irisshaders.iris.api.v0.IrisApi", false, IrisCompat.class.getClassLoader());
                Object api = apiClass.getMethod("getInstance").invoke(null);
                Method shaderPackMethod = apiClass.getMethod("isShaderPackInUse");
                Method shadowPassMethod = apiClass.getMethod("isRenderingShadowPass");
                // Resolve and call both documented 1.21.1 API methods up front; no Iris linkage is needed at compile time.
                if (!(shaderPackMethod.invoke(api) instanceof Boolean)
                        || !(shadowPassMethod.invoke(api) instanceof Boolean)) return null;
                return new IrisAccess(api, shaderPackMethod, shadowPassMethod);
            } catch (ClassNotFoundException | NoSuchMethodException | IllegalAccessException
                    | InvocationTargetException | LinkageError | RuntimeException exception) {
                return null;
            }
        }

        private boolean isShaderPackInUse() {
            if (this.api == null) return false;
            try {
                return Boolean.TRUE.equals(this.shaderPackMethod.invoke(this.api));
            } catch (IllegalAccessException | InvocationTargetException | LinkageError | RuntimeException exception) {
                return false;
            }
        }

        private boolean isRenderingShadowPass() {
            if (this.api == null) return false;
            try {
                return Boolean.TRUE.equals(this.shadowPassMethod.invoke(this.api));
            } catch (IllegalAccessException | InvocationTargetException | LinkageError | RuntimeException exception) {
                return false;
            }
        }
    }
}
