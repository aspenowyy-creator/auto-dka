package pl.starclient;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;

public class MenuScreen extends Screen {
    public MenuScreen() {
        super(Component.literal("StarClient"));
    }

    @Override
    protected void init() {
        int lewa = width / 2 - 155, prawa = width / 2 + 5, y = 36, i = 0;
        for (StarClient.Cheat c : StarClient.Cheat.values()) {
            addRenderableWidget(Button.builder(napis(c), b -> {
                StarClient.przelacz(minecraft, c);
                b.setMessage(napis(c));
            }).bounds(i % 2 == 0 ? lewa : prawa, y + i / 2 * 22, 150, 20).build());
            i++;
        }
        int dol = y + (i + 1) / 2 * 22 + 8;
        akcja("Dzien", "time set day", lewa, dol);
        akcja("Noc", "time set night", prawa, dol);
        akcja("Ladna pogoda", "weather clear", lewa, dol + 22);
        akcja("Deszcz", "weather rain", prawa, dol + 22);
    }

    private static Component napis(StarClient.Cheat c) {
        return Component.literal(c.nazwa + (c.wlaczony ? ": WL" : ": WYL"));
    }

    private void akcja(String nazwa, String komenda, int x, int y) {
        addRenderableWidget(Button.builder(Component.literal(nazwa), b -> {
            IntegratedServer s = StarClient.serwer(minecraft);
            if (s != null) StarClient.komenda(s, komenda);
        }).bounds(x, y, 150, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(font, "StarClient", width / 2, 16, 0xFFFFD700);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
