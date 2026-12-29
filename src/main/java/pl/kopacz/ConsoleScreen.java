package pl.kopacz;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class ConsoleScreen extends Screen {
    private final EditBox[] fields = new EditBox[6];

    public ConsoleScreen() {
        super(Component.literal("Kopacz"));
    }

    @Override
    protected void init() {
        int left = width / 2 - 150;
        label(left, 20, "KOPACZ: zaznacz dwa przeciwległe rogi (X Y Z)");
        row(left, 40, 0, "Róg 1", Bot.pos1);
        row(left, 66, 3, "Róg 2", Bot.pos2);
        label(left, 94, "\"Celownik\" = blok, na który patrzysz. \"Tu\" = blok pod nogami.");
        button(left, 112, 147, "START", () -> {
            if (read() && Bot.start()) minecraft.gui.setScreen(null);
        });
        button(left + 153, 112, 147, "STOP", () -> Bot.stop("zatrzymane w konsoli"));
        button(left, 138, 300, "Zamknij (zapisz rogi)", () -> {
            read();
            minecraft.gui.setScreen(null);
        });
    }

    private void row(int left, int y, int offset, String name, BlockPos value) {
        label(left, y + 6, name);
        for (int i = 0; i < 3; i++) {
            EditBox box = new EditBox(font, left + 40 + i * 52, y, 48, 20, Component.literal(name + " " + "XYZ".charAt(i)));
            if (value != null) box.setValue(String.valueOf(i == 0 ? value.getX() : i == 1 ? value.getY() : value.getZ()));
            fields[offset + i] = addRenderableWidget(box);
        }
        button(left + 198, y, 66, "Celownik", () -> {
            HitResult hit = minecraft.player.pick(64.0, 1.0f, false);
            if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) set(offset, b.getBlockPos());
        });
        button(left + 268, y, 32, "Tu", () -> set(offset, minecraft.player.blockPosition().below()));
    }

    private void set(int offset, BlockPos p) {
        fields[offset].setValue(String.valueOf(p.getX()));
        fields[offset + 1].setValue(String.valueOf(p.getY()));
        fields[offset + 2].setValue(String.valueOf(p.getZ()));
        read();
    }

    private BlockPos parse(int offset) {
        try {
            return new BlockPos(Integer.parseInt(fields[offset].getValue().trim()),
                    Integer.parseInt(fields[offset + 1].getValue().trim()),
                    Integer.parseInt(fields[offset + 2].getValue().trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean read() {
        Bot.pos1 = parse(0);
        Bot.pos2 = parse(3);
        return Bot.pos1 != null && Bot.pos2 != null;
    }

    private void label(int x, int y, String text) {
        addRenderableWidget(new StringWidget(x, y, font.width(text), 9, Component.literal(text), font));
    }

    private void button(int x, int y, int w, String text, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 20).build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
