package org.geysermc.hydraulic.nativeui;

/** State lives on the owning ServerPlayer and is never looked up by name or client window ID. */
public interface NativeOwner {
    NativeBinding hydraulicNativeBinding();
}
