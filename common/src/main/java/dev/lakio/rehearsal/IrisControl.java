package dev.lakio.rehearsal;

import java.util.Optional;

/**
 * Switches Iris's shader pack in place, through reflection (Iris may be
 * absent), so a scenario measures several packs in one game session: the
 * pack's name is saved in Iris's config, shaders turned on or off through
 * Iris's public API, and the pipeline reloaded.
 */
final class IrisControl {

    private IrisControl() {
    }

    static boolean available() {
        try {
            Class.forName("net.irisshaders.iris.Iris");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /**
     * Selects a pack by its file name in {@code shaderpacks/} and applies it,
     * or turns shaders off when {@code pack} is null.
     *
     * @return null when done, else why not
     */
    static String setShaderPack(String pack) {
        if (!available()) {
            return "Iris is not installed";
        }
        try {
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
            boolean enable = pack != null;
            if (enable) {
                Object config = iris.getMethod("getIrisConfig").invoke(null);
                config.getClass().getMethod("setShaderPackName", String.class).invoke(config, pack);
                try {
                    config.getClass().getMethod("save").invoke(config);
                } catch (NoSuchMethodException ignored) {
                    // reload() reads the config in memory
                }
            }
            Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object api = apiClass.getMethod("getInstance").invoke(null);
            Object apiConfig = apiClass.getMethod("getConfig").invoke(api);
            apiConfig.getClass().getMethod("setShadersEnabledAndApply", boolean.class).invoke(apiConfig, enable);
            iris.getMethod("reload").invoke(null);
            return null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Throwable cause = e instanceof java.lang.reflect.InvocationTargetException i && i.getCause() != null
                    ? i.getCause() : e;
            Rehearsal.LOG.warn("Shader pack switch to {} failed", pack, cause);
            return cause.toString();
        }
    }

    /** The pack Iris has loaded, if any. */
    static Optional<String> currentPackName() {
        if (!available()) {
            return Optional.empty();
        }
        try {
            Object name = Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPackName").invoke(null);
            return Optional.ofNullable(name == null ? null : name.toString());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return Optional.empty();
        }
    }
}
