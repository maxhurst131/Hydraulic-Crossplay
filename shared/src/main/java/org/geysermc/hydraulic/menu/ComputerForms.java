package org.geysermc.hydraulic.menu;

import dan200.computercraft.core.input.ComputerInput;
import dan200.computercraft.core.util.StringUtil;
import dan200.computercraft.shared.computer.core.ServerComputer;
import dan200.computercraft.shared.computer.inventory.AbstractComputerMenu;
import dan200.computercraft.shared.computer.inventory.ComputerMenuWithoutInventory;
import dan200.computercraft.shared.lectern.PocketComputerLecternMenu;
import dan200.computercraft.shared.media.PrintoutMenu;
import dan200.computercraft.shared.media.items.PrintoutData;
import dan200.computercraft.shared.peripheral.printer.PrinterMenu;
import dan200.computercraft.shared.turtle.inventory.TurtleMenu;
import org.geysermc.cumulus.form.CustomForm;

import java.util.ArrayList;
import java.util.List;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;
import static org.geysermc.hydraulic.menu.FormText.clean;

/** CC: Tweaked's own menu owns the computer, input state, permissions and lifetime. */
final class ComputerForms {
    // Physical key codes used by CraftOS. Never load GLFW on a dedicated server.
    private record Key(String name, int code) {}
    private static final List<Key> KEYS = List.of(
            new Key("Up", 265), new Key("Down", 264), new Key("Left", 263), new Key("Right", 262),
            new Key("Tab", 258), new Key("Space", 32), new Key("Escape", 256), new Key("Delete", 261),
            new Key("Home", 268), new Key("End", 269), new Key("Page up", 266), new Key("Page down", 267));
    private static final int ENTER = 257;
    private static final int BACKSPACE = 259;
    private final BedrockMenu ui;
    private final ServerComputer computer;
    private final ComputerInput input;
    private final boolean turtle;
    private int row = -1;
    private int column = -1;

    static boolean open(BedrockMenu ui) {
        if (ui.id.equals("computercraft:printout") && ui.menu instanceof PrintoutMenu printout) {
            printout(ui, printout);
            return true;
        }
        if (!(ui.menu instanceof AbstractComputerMenu menu)) return false;
        boolean supported = switch (ui.id) {
            case "computercraft:computer", "computercraft:pocket_computer_no_term" ->
                    menu.getClass() == ComputerMenuWithoutInventory.class;
            case "computercraft:pocket_computer_lectern" -> menu instanceof PocketComputerLecternMenu;
            case "computercraft:turtle" -> menu instanceof TurtleMenu;
            default -> false;
        };
        if (!supported) return false;
        new ComputerForms(ui, menu).show();
        return true;
    }

    private static void printout(BedrockMenu ui, PrintoutMenu menu) {
        var held = menu.getPrintout().copy();
        var document = PrintoutData.getOrEmpty(held);
        int pages = document.pages();
        int current = menu.getPage();
        if (current < 0 || current >= pages || held.isEmpty()) {
            ui.close();
            return;
        }
        var body = new StringBuilder();
        int start = current * PrintoutData.LINES_PER_PAGE;
        int end = Math.min(document.lines().size(), start + PrintoutData.LINES_PER_PAGE);
        for (int i = start; i < end; i++) {
            if (i != start) body.append('\n');
            body.append(TerminalPage.cells(document.lines().get(i).text(), 0, PrintoutData.LINE_LENGTH));
        }
        var buttons = new ArrayList<Button>();
        // The server also owns a lectern's current page. Ignore a response
        // after a page turn by another player or replacement of the document.
        java.util.function.IntConsumer turn = target -> {
            if (current == menu.getPage() && net.minecraft.world.item.ItemStack.matches(held, menu.getPrintout())) {
                menu.clickMenuButton(ui.player, PrintoutMenu.PAGE_BUTTON_OFFSET + target);
            }
            printout(ui, menu);
        };
        if (current > 0) buttons.add(new Button("Previous page", () -> turn.accept(current - 1)));
        if (current + 1 < pages) buttons.add(new Button("Next page", () -> turn.accept(current + 1)));
        buttons.add(new Button("Refresh", () -> printout(ui, menu)));
        String title = clean(document.title(), 32);
        if (title.isEmpty()) title = "Printout";
        String text = body.toString().stripTrailing();
        ui.show(title + " · " + (current + 1) + "/" + pages, text.isEmpty() ? "Blank page" : text, buttons);
    }

    private ComputerForms(BedrockMenu ui, AbstractComputerMenu menu) {
        this.ui = ui;
        this.computer = menu.getComputer();
        this.input = menu.getInput().getComputerInput();
        this.turtle = menu instanceof TurtleMenu && turtleSlots(ui);
    }

    /** CC 1.122 exposes 16 storage slots, 36 player slots, then two upgrade slots. */
    private static boolean turtleSlots(BedrockMenu ui) {
        if (ui.menu.slots.size() != 54) return false;
        for (int i = 0; i < 54; i++) {
            var slot = ui.menu.getSlot(i);
            boolean playerSlot = i >= 16 && i < 52;
            if (slot.index != i || slot.isFake() || (slot.container == ui.player.getInventory()) != playerSlot) return false;
            if (!playerSlot && slot.getContainerSlot() != (i < 16 ? i : i - 52)) return false;
        }
        return true;
    }

    static String slotStatus(BedrockMenu ui) {
        if (ui.menu instanceof TurtleMenu turtle) return "\nSelected slot · " + (turtle.getSelectedSlot() + 1);
        if (ui.menu instanceof PrinterMenu printer) return printer.isPrinting() ? "\nPrinting" : "\nReady";
        return "";
    }

    private String title() {
        String label = clean(computer.getLabel(), 24);
        if (label.isEmpty()) label = ui.menu instanceof TurtleMenu ? "Turtle" : "Computer";
        return label + " #" + computer.getID();
    }

    private void show() {
        show("");
    }

    private void show(String notice) {
        var buttons = new ArrayList<Button>();
        buttons.add(new Button("Refresh", this::show));
        String content = "Power is off.";
        // The computer worker can shut down mid-render. Draw one consistent state,
        // then check live power again when processing each action.
        boolean powered = computer.isOn();
        if (powered) {
            // Reconstruct a point-in-time snapshot. The live terminal may be
            // running on the mod's computer thread while the form is composed.
            var screen = computer.getTerminalState().create();
            int w = screen.getWidth();
            int h = screen.getHeight();
            var page = TerminalPage.render(w, h, screen.getCursorX(), screen.getCursorY(), column, row,
                    y -> screen.getLine(y).toString());
            content = page.text();
            buttons.add(new Button("Send text", this::text));
            buttons.add(new Button("Enter", () -> key(ENTER)));
            buttons.add(new Button("Backspace", () -> key(BACKSPACE)));
            buttons.add(new Button("More keys", this::keys));
            if (screen.isColour()) buttons.add(new Button("Pointer", () -> pointer(w, h)));
            if (page.top() > 0) buttons.add(new Button("Previous rows", () -> {
                row = Math.max(0, page.top() - TerminalPage.ROWS);
                show();
            }));
            if (page.bottom() < h) buttons.add(new Button("Next rows", () -> { row = page.bottom(); show(); }));
            if (page.left() > 0) buttons.add(new Button("Earlier columns", () -> {
                column = Math.max(0, page.left() - TerminalPage.COLUMNS);
                show();
            }));
            if (page.right() < w) buttons.add(new Button("Later columns", () -> { column = page.right(); show(); }));
            if (row >= 0 || column >= 0) buttons.add(new Button("Follow cursor", this::follow));
        }
        if (turtle) buttons.add(new Button("Turtle inventory", () -> {
            if (!turtleSlots(ui)) ui.close();
            else new SlotForms(ui, MenuLayout.GENERIC).turtle(this::show);
        }));
        if (powered) buttons.add(new Button("Power options", this::power));
        else buttons.add(new Button("Turn on", () -> {
            if (!computer.isOn()) computer.turnOn();
            ui.afterInput(this::follow);
        }));
        ui.show(title(), notice.isEmpty() ? content : notice + "\n\n" + content, buttons);
    }

    private void follow() {
        column = row = -1;
        show();
    }

    private void text() {
        ui.input(CustomForm.builder().title("Send text")
                .input("One line, up to 512 characters", "Text")
                .toggle("Press Enter after pasting", true), answer -> {
            String value = answer.asInput(0);
            if (value == null || value.length() > 1024 || value.codePoints().anyMatch(Character::isISOControl)) {
                show("Use a single line of printable text.");
                return;
            }
            var bytes = StringUtil.getClipboardString(value);
            // CC normally clips or drops unknown characters. Reject a partial
            // line instead of submitting a command different from the one shown.
            if (bytes.remaining() != value.codePointCount(0, value.length())) {
                show("Text is too long or contains unsupported characters. Nothing was sent.");
                return;
            }
            if (!computer.isOn()) {
                show();
                return;
            }
            if (bytes.hasRemaining()) {
                if (bytes.remaining() == 1) input.charTyped(bytes.get());
                else input.paste(bytes);
            }
            if (answer.asToggle(1)) tap(ENTER);
            ui.afterInput(this::follow);
        }, this::show);
    }

    private void keys() {
        var buttons = new ArrayList<Button>();
        for (var key : KEYS) buttons.add(new Button(key.name(), () -> key(key.code())));
        buttons.add(new Button("Back to terminal", this::show));
        ui.show("More keys", title(), buttons, this::show);
    }

    private void key(int code) {
        if (computer.isOn()) tap(code);
        ui.afterInput(this::follow);
    }

    private void tap(int code) {
        input.keyDown(code, false);
        try {
            if (code == 32) input.charTyped((byte) ' ');
        } finally {
            input.keyUp(code);
        }
    }

    private void pointer(int width, int height) {
        ui.input(CustomForm.builder().title("Pointer")
                .input("Column · 1–" + width, "1")
                .input("Row · 1–" + height, "1")
                .dropdown("Action", List.of("Left click", "Right click", "Middle click", "Scroll up", "Scroll down"), 0),
                answer -> {
                    int x = TerminalPage.coordinate(answer.asInput(0), width);
                    int y = TerminalPage.coordinate(answer.asInput(1), height);
                    int action = answer.asDropdown(2);
                    if (!computer.isOn() || x < 1 || y < 1 || action < 0 || action > 4) {
                        show("Pointer action cancelled. Use a position inside the screen.");
                        return;
                    }
                    var now = computer.getTerminalState().create();
                    if (!now.isColour() || width != now.getWidth() || height != now.getHeight()) {
                        show("Screen changed. Try again.");
                        return;
                    }
                    if (action < 3) {
                        input.mouseClick(action + 1, x, y);
                        input.mouseUp(action + 1, x, y);
                    } else input.mouseScroll(action == 3 ? -1 : 1, x, y);
                    ui.afterInput(this::show);
                }, this::show);
    }

    private void power() {
        ui.show("Power options", title() + "\nUnsaved work may be lost.",
                List.of(new Button("Back to terminal", this::show),
                        new Button("Restart", () -> confirm(true)),
                        new Button("Shut down", () -> confirm(false))), this::show);
    }

    private void confirm(boolean restart) {
        String action = restart ? "Restart" : "Shut down";
        ui.show(action, action + " " + title() + "?", List.of(new Button("Cancel", this::show),
                new Button("Confirm", () -> {
                    if (computer.isOn()) {
                        if (restart) computer.reboot();
                        else computer.shutdown();
                    }
                    ui.afterInput(this::follow);
                })), this::show);
    }
}
