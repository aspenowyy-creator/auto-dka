package pl.autolodka;

import java.util.List;

/** Czysta matematyka autopilota (bez klas Minecrafta). Punkt to {x, z}. */
public final class Sterowanie {
    public record Klawisze(boolean przod, boolean tyl, boolean lewo, boolean prawo, boolean koniec) {}

    private final List<double[]> trasa;
    private int indeks;

    public Sterowanie(List<double[]> trasa, double x, double z) {
        this.trasa = trasa;
        this.indeks = najblizszy(trasa, x, z, 0, trasa.size() - 1);
    }

    public static int najblizszy(List<double[]> t, double x, double z, int od, int doo) {
        int best = od;
        for (int i = od + 1; i <= Math.min(doo, t.size() - 1); i++) {
            if (odl(t.get(i), x, z) < odl(t.get(best), x, z)) best = i;
        }
        return best;
    }

    public static double odl(double[] p, double x, double z) {
        return Math.hypot(p[0] - x, p[1] - z);
    }

    private static double kat(double a) {
        a %= 360;
        if (a >= 180) a -= 360;
        if (a < -180) a += 360;
        return a;
    }

    /** yaw w stopniach jak w grze, obrot = zmiana yaw w ostatnim ticku, vx/vz w blokach/tick. */
    public Klawisze tick(double x, double z, double yaw, double obrot, double vx, double vz, boolean lod) {
        double predkosc = Math.hypot(vx, vz);
        indeks = najblizszy(trasa, x, z, indeks, indeks + 15);
        int ostatni = trasa.size() - 1;
        double doMety = odl(trasa.get(ostatni), x, z);
        if (indeks >= ostatni - 1 && doMety < 3) return new Klawisze(false, false, false, false, true);

        // parametry dobrane w symulacji; na lodzie patrzymy dalej i ograniczamy predkosc
        double wyprzedzenie = Math.min(14, lod ? 7 + predkosc * 5 : Math.max(4, 3 + predkosc * 6));
        int cel = indeks;
        while (cel < ostatni && odl(trasa.get(cel), x, z) < wyprzedzenie) cel++;
        double[] p = trasa.get(cel);

        double docelowy = Math.toDegrees(Math.atan2(-(p[0] - x), p[1] - z));
        if (lod && predkosc > 0.05) {
            // na lodzie lodka slizga sie bokiem, wiec celujemy z poprawka na poslizg
            double kierunekRuchu = Math.toDegrees(Math.atan2(-vx, vz));
            docelowy += 1.5 * Math.max(-60, Math.min(60, kat(docelowy - kierunekRuchu)));
        }
        double blad = kat(docelowy - yaw);
        // lodka ma bezwladnosc obrotu, wiec odejmujemy to, o ile jeszcze sama sie obroci
        double korekta = blad - obrot * 6;

        boolean prawo = korekta > 4;
        boolean lewo = korekta < -4;
        boolean przod = lod ? Math.abs(blad) < 30 && predkosc < 0.45 : Math.abs(blad) < 60;
        boolean blisko = cel == ostatni && doMety < predkosc * 10;
        return new Klawisze(przod && !blisko, blisko && predkosc > 0.25, lewo, prawo, false);
    }
}
