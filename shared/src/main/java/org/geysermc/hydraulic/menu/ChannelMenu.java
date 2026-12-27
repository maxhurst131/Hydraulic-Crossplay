package org.geysermc.hydraulic.menu;

import java.util.List;

/** A channel picker is its own server menu, distinct from the storage to which it leads. */
public interface ChannelMenu extends ItemStorageMenu {
    record Choice(String scope, int number, String name, Object identity, boolean owned) {}
    @Override default List<Entry> entries() { return List.of(); }
    @Override default String title() { return "Tesseract channels"; }
    List<Choice> choices();
    void createPrivate(String name);
    void select(Choice choice);
    void rename(Choice choice, String name);
}
