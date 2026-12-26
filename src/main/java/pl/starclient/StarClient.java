package pl.starclient;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.lwjgl.glfw.GLFW;

/** Menu cheatow pod prawym Shiftem. Dziala tylko w grze jednoosobowej. */
public class StarClient implements ClientModInitializer {
    /** Przelaczniki w menu. efekt == null oznacza funkcje obslugiwana w kodzie. */
    enum Cheat {
        LOT("Latanie", null, 0),
        FULLBRIGHT("Fullbright", "minecraft:night_vision", 0),
        SZYBKOSC("Szybkie bieganie", "minecraft:speed", 2),
        SKOK("Wysoki skok", "minecraft:jump_boost", 2),
        KOPANIE("Szybkie kopanie", "minecraft:haste", 4),
        SILA("Sila", "minecraft:strength", 4),
        ODPORNOSC("Brak obrazen", "minecraft:resistance", 4),
        ODDECH("Oddychanie pod woda", "minecraft:water_breathing", 0),
        UPADEK("Brak obrazen od upadku", null, 0);

        final String nazwa, efekt;
        final int poziom;
        boolean wlaczony;

        Cheat(String nazwa, String efekt, int poziom) {
            this.nazwa = nazwa;
            this.efekt = efekt;
            this.poziom = poziom;
        }
    }

    private KeyMapping klawiszMenu;
    private int tiki;

    @Override
    public void onInitializeClient() {
        klawiszMenu = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.starclient.menu",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath("starclient", "main"))));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("starclient", "lista"), (g, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.options.hideGui || serwer(mc) == null) return;
            // lista pod licznikiem lodki
            g.drawString(mc.font, "StarClient", 6, 52, 0xFFFFD700, true);
            int y = 64;
            for (Cheat c : Cheat.values()) {
                if (!c.wlaczony) continue;
                g.drawString(mc.font, c.nazwa, 6, y, 0xFF55FF55, true);
                y += 10;
            }
        });
    }

    /** Serwer wbudowany tylko wtedy, gdy grasz sam (bez otwartej sieci LAN). */
    static IntegratedServer serwer(Minecraft mc) {
        IntegratedServer s = mc.getSingleplayerServer();
        return mc.player != null && s != null && !s.isPublished() ? s : null;
    }

    private void tick(Minecraft mc) {
        while (klawiszMenu.consumeClick()) {
            if (serwer(mc) != null) {
                mc.setScreen(new MenuScreen());
            } else if (mc.player != null) {
                mc.player.displayClientMessage(
                        Component.literal("StarClient dziala tylko w grze jednoosobowej"), true);
            }
        }
        IntegratedServer s = serwer(mc);
        if (s == null) return;
        boolean odswiez = ++tiki % 40 == 0; // efekty znikaja po smierci, wiec je odnawiamy
        var id = mc.player.getUUID();
        s.execute(() -> {
            ServerPlayer gracz = s.getPlayerList().getPlayer(id);
            if (gracz == null) return;
            if (Cheat.LOT.wlaczony && !gracz.getAbilities().mayfly) {
                gracz.getAbilities().mayfly = true;
                gracz.onUpdateAbilities();
            }
            if (Cheat.UPADEK.wlaczony || Cheat.LOT.wlaczony) gracz.resetFallDistance();
            if (odswiez) {
                for (Cheat c : Cheat.values()) {
                    if (c.wlaczony && c.efekt != null) daj(s, gracz, c);
                }
            }
        });
    }

    static void przelacz(Minecraft mc, Cheat c) {
        IntegratedServer s = serwer(mc);
        if (s == null) return;
        c.wlaczony = !c.wlaczony;
        boolean wlaczony = c.wlaczony;
        var id = mc.player.getUUID();
        s.execute(() -> {
            ServerPlayer gracz = s.getPlayerList().getPlayer(id);
            if (gracz == null) return;
            if (c.efekt != null) {
                if (wlaczony) daj(s, gracz, c);
                else komenda(s, "effect clear " + gracz.getScoreboardName() + " " + c.efekt);
            } else if (c == Cheat.LOT && !wlaczony && !gracz.isCreative() && !gracz.isSpectator()) {
                gracz.getAbilities().mayfly = false;
                gracz.getAbilities().flying = false;
                gracz.onUpdateAbilities();
                gracz.resetFallDistance();
            }
        });
    }

    private static void daj(IntegratedServer s, ServerPlayer gracz, Cheat c) {
        komenda(s, "effect give " + gracz.getScoreboardName() + " " + c.efekt + " infinite " + c.poziom + " true");
    }

    static void komenda(IntegratedServer s, String tekst) {
        s.execute(() -> s.getCommands().performPrefixedCommand(
                s.createCommandSourceStack().withSuppressedOutput(), tekst));
    }
}
