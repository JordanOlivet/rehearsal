package dev.lakio.rehearsal;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The mods under test, which add their own state, quiet rule and verbs
 * without depending on Rehearsal: each names a class with a public no-argument
 * constructor through {@code -Drehearsal.extensions=<class>[,<class>...]},
 * and Rehearsal calls these optional public methods by name, JDK types only:
 *
 * <pre>
 * String name()                        the key of its state (default: the class's simple name)
 * Map&lt;String, Object&gt; state()         added to "state" and to a replay's reply
 * Boolean quiet()                      for "wait stable": false while it is busy, null for no opinion
 * String run(List&lt;String&gt; words)      a verb Rehearsal does not know: a reply message, or null
 *                                      when the verb is not its own; IllegalArgumentException
 *                                      for a wrong use (its message is the reply)
 * double[] point(String name)          for "cursor point": {x, y} in GUI pixels of the screen, or
 *                                      null when the name is not its own; IllegalArgumentException
 *                                      for a wrong use
 * </pre>
 *
 * So a mod keeps one small class and no compile dependency, and ships it in
 * its jar where it does nothing without Rehearsal. Loaded on the first tick,
 * after every mod. Client thread only.
 */
final class Extensions {

    private record Extension(String name, Object target, Method state, Method quiet, Method run, Method point) {
    }

    private final List<Extension> extensions = new ArrayList<>();

    static Extensions load(String classNames) {
        Extensions result = new Extensions();
        for (String raw : classNames.split(",")) {
            String name = raw.strip();
            if (name.isEmpty()) {
                continue;
            }
            try {
                Class<?> type = find(name);
                Object target = type.getConstructor().newInstance();
                Method nameMethod = method(type, "name");
                String key = nameMethod != null ? String.valueOf(nameMethod.invoke(target)) : type.getSimpleName();
                result.extensions.add(new Extension(key, target, method(type, "state"), method(type, "quiet"),
                        method(type, "run", List.class), method(type, "point", String.class)));
                Rehearsal.LOG.info("Rehearsal extension {} loaded ({})", key, name);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                Rehearsal.LOG.error("Rehearsal extension {} could not load: {}", name, e.toString());
            }
        }
        return result;
    }

    private static Class<?> find(String name) throws ClassNotFoundException {
        try {
            return Class.forName(name, true, Extensions.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            ClassLoader context = Thread.currentThread().getContextClassLoader();
            if (context == null) {
                throw e;
            }
            return Class.forName(name, true, context);
        }
    }

    private static Method method(Class<?> type, String name, Class<?>... parameters) {
        try {
            return type.getMethod(name, parameters);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    boolean isEmpty() {
        return extensions.isEmpty();
    }

    /** Every extension's state, by name. */
    Map<String, Object> state() {
        Map<String, Object> all = new LinkedHashMap<>();
        for (Extension e : extensions) {
            if (e.state() != null) {
                try {
                    all.put(e.name(), e.state().invoke(e.target()));
                } catch (ReflectiveOperationException | RuntimeException ex) {
                    all.put(e.name(), Map.of("error", cause(ex)));
                }
            }
        }
        return all;
    }

    /** Whether every extension with an opinion is quiet. */
    boolean quiet() {
        for (Extension e : extensions) {
            if (e.quiet() != null) {
                try {
                    if (Boolean.FALSE.equals(e.quiet().invoke(e.target()))) {
                        return false;
                    }
                } catch (ReflectiveOperationException | RuntimeException ex) {
                    Rehearsal.LOG.warn("Rehearsal extension {}: quiet() failed: {}", e.name(), cause(ex));
                }
            }
        }
        return true;
    }

    /**
     * Offers a verb to the extensions in order.
     *
     * @return the first reply, or null when none takes the verb
     * @throws IllegalArgumentException for a wrong use, with the extension's message
     */
    String run(List<String> words) {
        for (Extension e : extensions) {
            if (e.run() == null) {
                continue;
            }
            try {
                Object reply = e.run().invoke(e.target(), words);
                if (reply != null) {
                    return reply.toString();
                }
            } catch (InvocationTargetException ex) {
                if (ex.getCause() instanceof IllegalArgumentException wrong) {
                    throw wrong;
                }
                throw new IllegalStateException(e.name() + ": " + cause(ex));
            } catch (ReflectiveOperationException | RuntimeException ex) {
                throw new IllegalStateException(e.name() + ": " + cause(ex));
            }
        }
        return null;
    }

    /**
     * Asks the extensions in order where a named point is (a control of the
     * mod under test), in GUI pixels of the screen.
     *
     * @return the first {x, y} an extension gives, or null when none knows the name
     * @throws IllegalArgumentException for a wrong use, with the extension's message
     */
    double[] point(String name) {
        for (Extension e : extensions) {
            if (e.point() == null) {
                continue;
            }
            try {
                Object reply = e.point().invoke(e.target(), name);
                if (reply instanceof double[] at && at.length == 2) {
                    return at;
                }
                if (reply != null) {
                    throw new IllegalStateException(e.name() + ": point() gave " + reply + ", not a double[2]");
                }
            } catch (InvocationTargetException ex) {
                if (ex.getCause() instanceof IllegalArgumentException wrong) {
                    throw wrong;
                }
                throw new IllegalStateException(e.name() + ": " + cause(ex));
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException(e.name() + ": " + cause(ex));
            }
        }
        return null;
    }

    private static String cause(Exception e) {
        Throwable t = e instanceof InvocationTargetException i && i.getCause() != null ? i.getCause() : e;
        return t.toString();
    }
}
