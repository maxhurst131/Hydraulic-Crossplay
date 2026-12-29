package qa;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import static qa.TestHost.*;

/** Real device activation, CraftOS, input and screen output. No CC classes are required at compile time. */
final class ComputerChecks {
    private enum Stage { PLACE, BOOT, OUTPUT, WIRED, UNPLUGGED, MONITOR, OFF, RESTART }
    private static final boolean WIRED = Boolean.getBoolean("hydraulic.integration.wired");
    private static final BlockPos LINK = WORK.east(2);
    private enum Device {
        DESKTOP("computer_advanced", true, null),
        NORMAL("computer_normal", false, null),
        TURTLE("turtle_advanced", true, null),
        POCKET("pocket_computer_normal", false, InteractionHand.MAIN_HAND),
        OFF_HAND("pocket_computer_advanced", true, InteractionHand.OFF_HAND);

        final String name;
        final boolean advanced;
        final InteractionHand hand;
        Device(String name, boolean advanced, InteractionHand hand) {
            this.name = name;
            this.advanced = advanced;
            this.hand = hand;
        }
    }

    private Stage stage = Stage.PLACE;
    private Device device = Device.DESKTOP;
    private int waiting;
    private String localModem;
    private String expected;

    private static void checkDisplayTraffic() {
        for (String name : new String[]{"computer_terminal", "pocket_computer_data", "pocket_computer_deleted"}) {
            var id = Identifier.fromNamespaceAndPath("computercraft", name);
            var packet = new ClientboundCustomPayloadPacket(new DiscardedPayload(id));
            check(capture(packet, true).isEmpty(), "redundant desktop payload suppressed " + name);
            // The unmodified NeoForge channel check may itself reject an
            // unadvertised mod on this synthetic Java control connection.
            try {
                var packets = capture(packet, false);
                check(packets.size() == 1 && packets.getFirst() == packet, "Java payload unchanged " + name);
            } catch (UnsupportedOperationException unadvertised) {
                check(unadvertised.getMessage().contains(id.toString()), "normal loader channel check " + name);
            }
        }
        var brand = new ClientboundCustomPayloadPacket(new BrandPayload("Hydraulic QA"));
        for (boolean bedrock : new boolean[]{true, false}) {
            var packets = capture(brand, bedrock);
            check(packets.size() == 1 && packets.getFirst() == brand, "brand payload unchanged");
        }
        log("CC traffic · three Java screen updates isolated to Bedrock forms · vanilla brand preserved");
    }

    private static void place(String name) throws Exception {
        reset();
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(WORK, block("computercraft:" + name).defaultBlockState(), 3);
        useBlock(WORK);
        check(form != null, "CC device " + name + " opened " + player.containerMenu.getClass().getName());
    }

    private void start() throws Exception {
        if (device == Device.DESKTOP) {
            checkDisplayTraffic();
            level.setBlock(WORK.above(), monitorState(), 3);
        }
        if (WIRED && device == Device.NORMAL) setupLink();
        if (device.hand == null) {
            place(device.name);
        } else {
            reset();
            var held = item("computercraft:" + device.name);
            player.setItemInHand(device.hand, held);
            held.use(level, player, device.hand);
            tickMenu();
        }
        check(form != null && title().startsWith(device == Device.TURTLE ? "Turtle #" : "Computer #"),
                "real CC terminal form " + device.name + " " + form);
        expected = "This is computer #" + title().substring(title().lastIndexOf('#') + 1);
        stage = Stage.BOOT;
    }

    /** Pre-place a modem at each end and a printer. The player supplies the missing cable. */
    private static void setupLink() throws Exception {
        reset();
        player.setPos(LINK.getX() + 0.5, LINK.getY(), LINK.getZ() + 1.5);
        level.setBlock(LINK, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(LINK.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(LINK.west(), block("computercraft:wired_modem_full").defaultBlockState(), 3);
        level.setBlock(LINK.east(), block("computercraft:wired_modem_full").defaultBlockState(), 3);
        level.setBlock(LINK.east(2), block("computercraft:printer").defaultBlockState(), 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, item("computercraft:cable"));
        BedrockUse.useOn(LINK.below());
        var state = level.getBlockState(LINK);
        check(state.is(block("computercraft:cable")) && player.getMainHandItem().isEmpty(), "placed one networking cable");
        // CC defines its own direction properties. Vanilla keys with the same name are distinct.
        for (String side : new String[]{"east", "west"}) {
            var property = state.getBlock().getStateDefinition().getProperty(side);
            check(property instanceof BooleanProperty connected && state.getValue(connected),
                    "cable joined the " + side + " modem: " + state);
        }
        BedrockUse.useOn(LINK.east());
    }

    private static net.minecraft.world.level.block.state.BlockState monitorState() {
        return block("computercraft:monitor_advanced").defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING,
                        net.minecraft.core.Direction.NORTH);
    }

    private static int monitorCommand() throws Exception {
        return level.getServer().getCommands().getDispatcher().execute("hydraulic monitor", player.createCommandSourceStack());
    }

    private static void lookAtMonitor(int distance, int yaw) {
        player.setPos(WORK.getX() + 0.5, WORK.getY(), WORK.getZ() + 0.5 + distance);
        player.setYRot(yaw);
        player.setXRot(0);
    }

    private void monitor(String text) throws Exception {
        check(text.contains("Running id on monitor top"), "CC redirected output · " + text);
        check(monitorCommand() == 0, "no nested monitor menu");
        click("Close");
        closed();
        lookAtMonitor(2, 180);
        check(monitorCommand() == 0, "no reading through the back");
        lookAtMonitor(-7, 0);
        check(monitorCommand() == 0, "no reading beyond normal reach");
        lookAtMonitor(-2, 0);
        var blocker = WORK.above().north();
        level.setBlock(blocker, Blocks.STONE.defaultBlockState(), 3);
        check(monitorCommand() == 0, "no reading through a solid block");
        level.setBlock(blocker, Blocks.AIR.defaultBlockState(), 3);
        check(monitorCommand() == 1, "open actual active CC monitor");
        tickMenu();
        check(form != null && title().startsWith("Monitor") && button("Send text") < 0, "read-only display");
        click("Refresh");
        String display = json().get("content").getAsString().replaceAll("\\s", "");
        check(display.contains(expected.replace(" ", "")), "actual monitor output · " + display + " expected " + expected);
        level.setBlock(WORK.above(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(WORK.above(), monitorState(), 3);
        click("Refresh");
        closed();
        check(form == null, "old view cannot target a replacement panel");
        level.setBlock(WORK.above(), Blocks.AIR.defaultBlockState(), 3);
        reset();
        useBlock(WORK);
        check(form != null && button("Power options") >= 0, "reopen after viewing monitor");
        log("CC monitor · CraftOS screen text, front, distance, occlusion and replacement checks");
    }

    private void command() throws Exception {
        check((button("Pointer") >= 0) == device.advanced, "pointer availability " + device.name);
        if (device == Device.DESKTOP) {
            click("Send text");
            answer("[\"id\\nnext\",true]");
            check(json().get("content").getAsString().contains("single line"), "no multiline paste");
            click("Send text");
            answer("[\"" + "x".repeat(513) + "\",true]");
            check(json().get("content").getAsString().contains("Nothing was sent"), "no partial command");
            click("Pointer");
            answer("[\"0\",\"1\",0]");
            check(json().get("content").getAsString().contains("cancelled"), "invalid pointer rejected");
            click("Pointer");
            answer("[\"1\",\"1\",0]");
            tickMenu();
            click("More keys");
            check(button("Up") >= 0 && button("Home") >= 0, "keyboard navigation");
            click("Back to terminal");
        }
        if (device == Device.NORMAL) {
            click("Send text");
            answer("[\"ix\",false]");
            tickMenu();
            click("Backspace");
            tickMenu();
            click("Send text");
            answer("[\"d\",false]");
            tickMenu();
            click("Enter");
        } else {
            click("Send text");
            answer("[\"id\",true]");
        }
    }

    private static void turtle() throws Exception {
        click("Turtle inventory");
        check(title().startsWith("Turtle inventory") && button("Slot 1") >= 0, "real turtle slots");
        var cargo = item("minecraft:cobblestone").copyWithCount(4);
        RegistryMenus.carry(0, cargo);
        check(button("Back to terminal") < 0, "cannot leave while carrying a stack");
        RegistryMenus.deposit("Slot 1");
        check(ItemStack.matches(player.containerMenu.getSlot(0).getItem(), cargo), "turtle received cargo");
        click("Next page");
        check(button("Slot 16") >= 0 && button("Left upgrade") >= 0 && button("Right upgrade") >= 0, "upgrade slots");
        click("Previous page");
        click("Slot 1");
        click("Pick up stack");
        RegistryMenus.backToInventory();
        check(ItemStack.matches(player.getInventory().getItem(9), cargo)
                && !player.containerMenu.getSlot(0).hasItem(), "turtle cargo returned exactly once");
        click("Back to terminal");
        check(title().startsWith("Turtle #"), "return to turtle terminal");
    }

    private static void peripheral(String name, String label, String material, int index) throws Exception {
        place(name);
        var sample = item(material);
        RegistryMenus.carry(0, sample);
        RegistryMenus.deposit(label);
        check(player.containerMenu.getSlot(index).getItem().is(sample.getItem()), "CC accepted " + material);
        click(label);
        click("Pick up stack");
        RegistryMenus.backToInventory();
        check(player.getInventory().getItem(9).is(sample.getItem()) && !player.containerMenu.getSlot(index).hasItem(),
                "CC returned " + material);
        click("Close");
        closed();
    }

    private static <T> void document(ItemStack book, net.minecraft.core.component.DataComponentType<T> type,
                                     String title) {
        var data = new com.google.gson.JsonObject();
        data.addProperty("title", title);
        var lines = new com.google.gson.JsonArray();
        for (int row = 0; row < 42; row++) {
            var line = new com.google.gson.JsonObject();
            String text = switch (row) {
                case 0 -> "  First entry";
                case 20 -> "Line twenty one";
                case 21 -> "Second page";
                case 41 -> "Last line";
                default -> "";
            };
            line.addProperty("text", text + " ".repeat(25 - text.length()));
            line.addProperty("foreground", "f".repeat(25));
            lines.add(line);
        }
        data.add("lines", lines);
        var value = type.codec().parse(com.mojang.serialization.JsonOps.INSTANCE, data).getOrThrow();
        book.set(type, value);
    }

    private static void printout() throws Exception {
        reset();
        var book = item("computercraft:printed_book");
        var type = net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE
                .getOptional(Identifier.parse("computercraft:printout")).orElseThrow();
        document(book, type, "Cloud notes");
        SlotWire.verify(book);
        player.setItemInHand(InteractionHand.MAIN_HAND, book);
        book.use(level, player, InteractionHand.MAIN_HAND);
        tickMenu();
        check(form != null && title().equals("Cloud notes · 1/2"), "CC printout first page");
        String text = json().get("content").getAsString();
        check(text.startsWith("  First entry") && text.endsWith("Line twenty one"), "indentation and last line");
        click("Next page");
        text = json().get("content").getAsString();
        check(text.startsWith("Second page") && text.endsWith("Last line")
                && button("Next page") < 0, "printout final page");
        click("Previous page");
        document(book, type, "Changed");
        click("Next page");
        check(title().equals("Changed · 1/2"), "never turn a replaced printout");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        click("Next page");
        closed();
        log("CC printout · two pages, live replacement and removed book refusal");
    }

    private void peripherals() throws Exception {
        printout();
        peripheral("disk_drive", "Media", "computercraft:disk", 0);
        peripheral("printer", "Paper 1", "minecraft:paper", 1);
        peripheral("printer", "Ink", "minecraft:black_dye", 0);
        reset();
        placeRestrictedComputer();
        log("CC devices · disk drive, printer inputs, turtle slots and restricted computer checks passed");
    }

    private static void placeRestrictedComputer() throws Exception {
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(WORK, block("computercraft:computer_command").defaultBlockState(), 3);
        useBlock(WORK);
        check(form == null, "ordinary player cannot control a command computer");
        closed();
    }

    private boolean next() throws Exception {
        cleanup();
        if (device == Device.OFF_HAND) {
            peripherals();
            cleanup();
            return true;
        }
        device = Device.values()[device.ordinal() + 1];
        stage = Stage.PLACE;
        return false;
    }

    boolean tick() throws Exception {
        if (stage == Stage.PLACE) {
            start();
            waiting = 0;
            return false;
        }
        // The fixture's player is never inserted into the world player list. Real players
        // run this tick in their inventory, keeping an equipped CC computer registered.
        if (device.hand != null) {
            var stack = player.getItemInHand(device.hand);
            check(stack.getItem() == item("computercraft:" + device.name).getItem(), "pocket identity");
            check(bridge() != null && player.containerMenu.stillValid(player), "pocket menu validity");
            var slot = device.hand == InteractionHand.MAIN_HAND
                    ? net.minecraft.world.entity.EquipmentSlot.MAINHAND : net.minecraft.world.entity.EquipmentSlot.OFFHAND;
            stack.inventoryTick(level, player, slot);
        }
        tickMenu();
        check(bridge() != null, "computer menu stayed open · " + device + " · " + stage);
        if (++waiting > 320) throw new AssertionError("CC timed out in " + device + " · " + stage + " · " + form);
        if (form == null || waiting % 4 != 0) return false;
        click("Refresh");
        check(form != null, "refresh reply · " + device + " · " + stage + " · " + waiting);
        String text = json().get("content").getAsString();
        boolean powered = button("Power options") >= 0;
        check((button("Turn on") >= 0) != powered, "one computer power state per refresh");
        for (String input : new String[]{"Send text", "Enter", "Backspace", "More keys"}) {
            check((button(input) >= 0) == powered, "consistent terminal control " + input);
        }
        if (!powered) check(button("Pointer") < 0 && text.contains("Power is off."), "powered-off terminal snapshot");
        switch (stage) {
            case BOOT -> {
                if (button("Send text") < 0 || !text.contains(">")) return false;
                command();
                stage = Stage.OUTPUT;
            }
            case OUTPUT -> {
                if (!text.contains(expected)) return false;
                log("CC terminal · " + device.name + " · " + expected + " · CraftOS reply on " + session.protocolVersion());
                if (WIRED && device == Device.NORMAL) {
                    click("Send text");
                    answer("[\"peripherals\",true]");
                    stage = Stage.WIRED;
                    waiting = 0;
                    return false;
                }
                if (device != Device.DESKTOP) {
                    if (device == Device.TURTLE) turtle();
                    if (device.hand != null) {
                        click("Send text");
                        player.setItemInHand(device.hand, ItemStack.EMPTY);
                        answer("[\"id\",true]");
                    } else click("Close");
                    closed();
                    return next();
                }
                click("Send text");
                answer("[\"monitor top id\",true]");
                stage = Stage.MONITOR;
            }
            case WIRED -> {
                int first = text.lastIndexOf("Attached Peripherals:");
                if (first < 0 || text.indexOf('>', first) < 0) return false;
                // CC advertises multiple types for a wired modem, e.g. left (modem, peripheral_hub).
                localModem = text.substring(first).lines()
                        .filter(line -> line.matches("[a-z]+ \\(modem(, [^)]+)?\\)")).findFirst().orElse(null);
                check(localModem != null, "connected local modem visible");
                check(text.substring(first).lines().anyMatch(line -> line.matches("printer_[0-9]+ \\(printer\\)")),
                        "remote printer visible through cable");
                // Simulate another player removing only the link. The local modem stays attached.
                level.setBlock(LINK, Blocks.AIR.defaultBlockState(), 3);
                stage = Stage.UNPLUGGED;
                waiting = 0;
            }
            case UNPLUGGED -> {
                if (waiting == 4) {
                    click("Send text");
                    answer("[\"peripherals\",true]");
                    return false;
                }
                int last = text.lastIndexOf("Attached Peripherals:");
                // Wait for the second command to finish before asserting absence of the printer.
                if (last <= text.indexOf("Attached Peripherals:") || text.indexOf('>', last) < 0) return false;
                check(text.substring(last).lines().anyMatch(localModem::equals), "same local modem still attached");
                check(!text.substring(last).contains("printer_"), "remote printer detached from the computer");
                click("Close");
                closed();
                log("CC wired · " + session.protocolVersion() + " · cable placed, remote printer found, removed link, local modem only");
                return next();
            }
            case MONITOR -> {
                // CraftOS can print the redirect banner before the last monitor write.
                // Only a new shell prompt after that banner signals command completion.
                int redirect = text.lastIndexOf("Running id on monitor top");
                if (redirect < 0 || waiting < 12 || text.indexOf('>', redirect) < 0) return false;
                monitor(text);
                click("Power options");
                click("Shut down");
                click("Cancel");
                check(button("Send text") >= 0, "power confirmation cancelled");
                click("Power options");
                click("Shut down");
                click("Confirm");
                stage = Stage.OFF;
            }
            case OFF -> {
                if (button("Turn on") < 0) return false;
                check(button("Send text") < 0, "no input while switched off");
                click("Turn on");
                stage = Stage.RESTART;
            }
            case RESTART -> {
                if (button("Send text") < 0 || !text.contains(">")) return false;
                click("Send text");
                player.setPos(FAR.getX(), FAR.getY(), FAR.getZ());
                answer("[\"id\",true]");
                closed();
                log("CC terminal · power off, boot and out-of-range refusal");
                return next();
            }
            default -> throw new AssertionError("unexpected computer test stage");
        }
        waiting = 0;
        return false;
    }

    void cleanup() {
        reset();
        if (WIRED && device == Device.NORMAL) {
            for (int dx = -1; dx <= 2; dx++) level.setBlock(LINK.east(dx), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(LINK.below(), Blocks.AIR.defaultBlockState(), 3);
        }
        if (device == Device.DESKTOP) level.setBlock(WORK.above(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 3);
    }
}
