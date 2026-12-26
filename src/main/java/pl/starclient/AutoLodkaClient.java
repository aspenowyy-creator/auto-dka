package pl.starclient;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.lwjgl.glfw.GLFW;

public class AutoLodkaClient implements ClientModInitializer {
    private final Path plik = FabricLoader.getInstance().getConfigDir().resolve("autolodka_trasa.txt");
    private final List<double[]> trasa = new ArrayList<>();

    private KeyMapping klawiszNagraj, klawiszPlyn, klawiszWroc, klawiszWidok;
    private AbstractBoat poprzedniaLodka;
    private double szybkosc; // bloki na sekunde, do licznika
    private boolean widok = true;
    private int tiki;
    private boolean nagrywa;
    private Sterowanie autopilot;
    private double ostatniX, ostatniZ, ostatniYaw, postojX, postojZ;
    private int tikiPostoju;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category kategoria = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("starclient", "main"));
        klawiszNagraj = klawisz("nagraj", GLFW.GLFW_KEY_K, kategoria);
        klawiszPlyn = klawisz("plyn", GLFW.GLFW_KEY_J, kategoria);
        klawiszWroc = klawisz("wroc", GLFW.GLFW_KEY_H, kategoria);
        klawiszWidok = klawisz("widok", GLFW.GLFW_KEY_V, kategoria);
        wczytaj();
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("starclient", "licznik"), this::rysuj);
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private KeyMapping klawisz(String nazwa, int kod, KeyMapping.Category kategoria) {
        return KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.starclient." + nazwa, InputConstants.Type.KEYSYM, kod, kategoria));
    }

    private void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            if (nagrywa) zapisz();
            nagrywa = false;
            if (autopilot != null) zatrzymaj(mc, null);
            return;
        }
        if (mc.isPaused()) return;

        AbstractBoat lodka = mc.player.getVehicle() instanceof AbstractBoat b
                && b.getControllingPassenger() == mc.player ? b : null;

        while (klawiszWidok.consumeClick()) widok = !widok;
        while (klawiszNagraj.consumeClick()) przelaczNagrywanie(mc, lodka);
        while (klawiszPlyn.consumeClick()) start(mc, lodka, false);
        while (klawiszWroc.consumeClick()) start(mc, lodka, true);

        if (lodka == null) {
            poprzedniaLodka = null;
            if (nagrywa) przelaczNagrywanie(mc, null);
            if (autopilot != null) zatrzymaj(mc, "Autopilot wylaczony: nie sterujesz lodka");
            return;
        }

        double x = lodka.getX(), z = lodka.getZ(), yaw = lodka.getYRot();
        if (lodka != poprzedniaLodka) {
            poprzedniaLodka = lodka;
            ostatniX = x;
            ostatniZ = z;
            ostatniYaw = yaw;
            szybkosc = 0;
        }
        double vx = x - ostatniX, vz = z - ostatniZ;
        double obrot = ((yaw - ostatniYaw) % 360 + 540) % 360 - 180;
        ostatniX = x;
        ostatniZ = z;
        ostatniYaw = yaw;
        szybkosc = szybkosc * 0.7 + Math.hypot(vx, vz) * 20 * 0.3;
        if (widok && ++tiki % 5 == 0) pokazTrase(mc, x, lodka.getY(), z);

        if (nagrywa && (trasa.isEmpty() || Sterowanie.odl(trasa.get(trasa.size() - 1), x, z) >= 2)) {
            trasa.add(new double[] {x, z});
        }

        if (autopilot != null) {
            Sterowanie.Klawisze k = autopilot.tick(x, z, yaw, obrot, vx, vz,
                    mc.level.getBlockState(BlockPos.containing(x, lodka.getY() - 0.1, z)).is(BlockTags.ICE));
            if (k.koniec()) {
                zatrzymaj(mc, "Jestes na miejscu");
                return;
            }
            if (++tikiPostoju >= 100) {
                if (Math.hypot(x - postojX, z - postojZ) < 1) {
                    zatrzymaj(mc, "Autopilot wylaczony: lodka utknela");
                    return;
                }
                tikiPostoju = 0;
                postojX = x;
                postojZ = z;
            }
            mc.options.keyUp.setDown(k.przod());
            mc.options.keyDown.setDown(k.tyl());
            mc.options.keyLeft.setDown(k.lewo());
            mc.options.keyRight.setDown(k.prawo());
        }
    }

    /** Swiecaca linia trasy (widzisz ja tylko Ty), ogien oznacza jej koniec. */
    private void pokazTrase(Minecraft mc, double x, double y, double z) {
        for (int i = 0; i < trasa.size(); i++) {
            double[] p = trasa.get(i);
            if (Sterowanie.odl(p, x, z) > 48) continue;
            boolean koniec = i == trasa.size() - 1 && !nagrywa;
            mc.level.addParticle(koniec ? ParticleTypes.FLAME : ParticleTypes.END_ROD,
                    p[0], y + 0.4, p[1], 0, 0, 0);
        }
    }

    private void rysuj(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (poprzedniaLodka == null || mc.player == null || mc.options.hideGui) return;
        String stan = nagrywa ? "NAGRYWANIE (" + trasa.size() + " pkt)"
                : autopilot != null ? "AUTOPILOT, meta za " + Math.round(autopilot.doMety()) + " m"
                : "sterowanie reczne";
        int kolor = nagrywa ? 0xFFFF5555 : autopilot != null ? 0xFF55FF55 : 0xFFAAAAAA;
        g.fill(4, 4, 164, 46, 0x90000000);
        g.fill(4, 4, 6, 46, kolor);
        g.drawString(mc.font, String.format(Locale.ROOT, "%.1f m/s  (%.0f km/h)", szybkosc, szybkosc * 3.6),
                10, 9, 0xFFFFFFFF, true);
        g.drawString(mc.font, stan, 10, 21, kolor, true);
        // pasek predkosci: pelny przy 40 m/s
        g.fill(10, 35, 158, 39, 0xFF333333);
        g.fill(10, 35, 10 + (int) (148 * Math.min(1, szybkosc / 40)), 39, 0xFF33CCFF);
    }

    private void przelaczNagrywanie(Minecraft mc, AbstractBoat lodka) {
        if (nagrywa) {
            nagrywa = false;
            zapisz();
            napisz(mc, "Zapisano trase: " + trasa.size() + " punktow");
        } else if (lodka == null) {
            napisz(mc, "Najpierw wsiadz do lodki (jako sterujacy)");
        } else {
            if (autopilot != null) zatrzymaj(mc, null);
            trasa.clear();
            nagrywa = true;
            napisz(mc, "Nagrywanie... plyn, a na mecie nacisnij ten klawisz ponownie");
        }
    }

    private void start(Minecraft mc, AbstractBoat lodka, boolean powrot) {
        if (autopilot != null) {
            zatrzymaj(mc, "Autopilot wylaczony");
            return;
        }
        if (nagrywa) {
            napisz(mc, "Najpierw zakoncz nagrywanie");
        } else if (lodka == null) {
            napisz(mc, "Najpierw wsiadz do lodki (jako sterujacy)");
        } else if (trasa.size() < 3) {
            napisz(mc, "Brak trasy, najpierw ja nagraj");
        } else {
            List<double[]> droga = new ArrayList<>(trasa);
            if (powrot) Collections.reverse(droga);
            double x = lodka.getX(), z = lodka.getZ();
            int i = Sterowanie.najblizszy(droga, x, z, 0, droga.size() - 1);
            if (Sterowanie.odl(droga.get(i), x, z) > 10) {
                napisz(mc, "Jestes za daleko od trasy (ponad 10 blokow)");
                return;
            }
            autopilot = new Sterowanie(droga, x, z);
            tikiPostoju = 0;
            postojX = x;
            postojZ = z;
            napisz(mc, powrot ? "Autopilot: powrot" : "Autopilot: plyne");
        }
    }

    private void zatrzymaj(Minecraft mc, String powod) {
        autopilot = null;
        mc.options.keyUp.setDown(false);
        mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        if (powod != null) napisz(mc, powod);
    }

    private void napisz(Minecraft mc, String tekst) {
        if (mc.player != null) mc.player.displayClientMessage(Component.literal(tekst), true);
    }

    private void zapisz() {
        List<String> linie = new ArrayList<>();
        for (double[] p : trasa) linie.add(String.format(Locale.ROOT, "%.2f;%.2f", p[0], p[1]));
        try {
            Files.write(plik, linie);
        } catch (IOException e) {
            System.err.println("[starclient] nie mozna zapisac trasy: " + e);
        }
    }

    private void wczytaj() {
        if (!Files.exists(plik)) return;
        try {
            for (String linia : Files.readAllLines(plik)) {
                String[] s = linia.split(";");
                trasa.add(new double[] {Double.parseDouble(s[0]), Double.parseDouble(s[1])});
            }
        } catch (IOException | RuntimeException e) {
            trasa.clear();
            System.err.println("[starclient] nie mozna wczytac trasy: " + e);
        }
    }
}
