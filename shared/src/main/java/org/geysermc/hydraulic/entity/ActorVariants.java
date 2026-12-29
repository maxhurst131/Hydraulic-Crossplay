package org.geysermc.hydraulic.entity;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Optional;

/** Only a numeric variant on the server's own tracked entity can select a numbered texture. */
record ActorVariants(int first, List<ActorAssets.Skin> skins) {
    static final int MAX_SKINS = 16;

    ActorVariants {
        skins = List.copyOf(skins);
        if (first < 0 || first > 1 || skins.isEmpty() || skins.size() > MAX_SKINS) throw new IllegalArgumentException();
    }

    static ActorVariants single(ActorAssets.Skin skin) {
        return new ActorVariants(0, List.of(skin));
    }

    // Mods do not share a variant interface. Never accept arbitrary method names or open
    // non-public members. ClassValue also permits class unloading on a development reload.
    private static final ClassValue<Optional<MethodHandle>> GETTER = new ClassValue<>() {
        @Override protected Optional<MethodHandle> computeValue(Class<?> type) {
            for (var result : List.of(int.class, byte.class, short.class)) {
                try {
                    var getter = MethodHandles.publicLookup().findVirtual(type, "getVariant", MethodType.methodType(result));
                    return Optional.of(getter.asType(MethodType.methodType(int.class, Object.class)));
                } catch (NoSuchMethodException | IllegalAccessException ignored) {
                    // A variant object, enum, static method or inaccessible getter cannot be inferred.
                } catch (LinkageError | SecurityException unavailable) {
                    break;
                }
            }
            return Optional.empty();
        }
    };

    // -1 means leave the proxy's own variant metadata completely alone. Unexpected
    // Java values in a known series use its first validated skin, never a wrapped index.
    int index(Object actor) {
        if (skins.size() == 1) return -1;
        if (actor != null) {
            var getter = GETTER.get(actor.getClass());
            if (getter.isPresent()) {
                try {
                    int value = (int) getter.get().invokeExact(actor);
                    if (value >= first && value < first + skins.size()) return value - first;
                } catch (Throwable failure) {
                    if (failure instanceof Error error && !(error instanceof LinkageError)) throw error;
                    if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
                }
            }
        }
        return 0;
    }
}
