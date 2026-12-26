package pl.starclient;

import java.util.ArrayList;
import java.util.List;

/** Czysta matematyka autopilota (bez klas Minecrafta). Punkt to {x, z}. */
public final class Sterowanie {
    public record Klawisze(boolean przod, boolean tyl, boolean lewo, boolean prawo, boolean koniec) {}

    // parametry dla lodu, dobrane w symulacji
    static double PATRZ_A = 4, PATRZ_B = 9, PATRZ_MAX = 18, POSLIZG = 1.5, ZAKRET = 0.25, HAMOWANIE = 35;
    static double PROG = 4, VMAX = 0.5, BEZW = 6;
    // dluga prosta na lodzie pozwala plynac duzo szybciej
    static double PROSTA_MAX = 1.6, PROSTA_HAM = 90, PROSTA_ZAPAS = 20, PROSTA_PATRZ = 28;

    private final List<double[]> trasa;
    private final double[] limit;
    private int indeks;
    private int skret;

    public Sterowanie(List<double[]> surowa, double x, double z) {
        this.trasa = wygladz(surowa);
        this.limit = new double[trasa.size()];
        for (int i = 0; i < trasa.size(); i++) limit[i] = predkoscWZakrecie(i);
        this.indeks = najblizszy(trasa, x, z, 0, trasa.size() - 1);
    }

    /** Usuwa drobne zygzaki z recznego nagrania, zeby lodka nie skrecala bez powodu. */
    public static List<double[]> wygladz(List<double[]> t) {
        List<double[]> wynik = new ArrayList<>(t.size());
        for (int i = 0; i < t.size(); i++) {
            int r = Math.min(3, Math.min(i, t.size() - 1 - i));
            double x = 0, z = 0;
            for (int j = i - r; j <= i + r; j++) {
                x += t.get(j)[0];
                z += t.get(j)[1];
            }
            wynik.add(new double[] {x / (2 * r + 1), z / (2 * r + 1)});
        }
        return wynik;
    }

    /** Bezpieczna predkosc na lodzie w punkcie i (bloki/tick), zalezna od ostrosci zakretu. */
    private double predkoscWZakrecie(int i) {
        int a = Math.max(0, i - 4), b = Math.min(trasa.size() - 1, i + 4);
        if (a == i || b == i) return 99;
        double zmiana = Math.abs(kat(kierunek(trasa.get(i), trasa.get(b)) - kierunek(trasa.get(a), trasa.get(i))));
        return zmiana < 12 ? 99 : ZAKRET * 90 / zmiana;
    }

    /** Ile blokow przed nami trasa biegnie prosto (w tym samym kierunku). */
    private double dlugoscProstej() {
        if (indeks + 3 >= trasa.size()) return 0;
        double[] start = trasa.get(indeks);
        double kurs = kierunek(start, trasa.get(indeks + 3));
        double droga = 0;
        for (int i = indeks + 1; i < trasa.size(); i++) {
            double[] p = trasa.get(i);
            droga = odl(p, start[0], start[1]);
            double bok = droga * Math.sin(Math.toRadians(kat(kierunek(start, p) - kurs)));
            if (Math.abs(bok) > 2) break;
        }
        return droga;
    }

    /** Ile blokow trasy zostalo do mety. */
    public double doMety() {
        double droga = 0;
        for (int i = indeks + 1; i < trasa.size(); i++) {
            droga += odl(trasa.get(i), trasa.get(i - 1)[0], trasa.get(i - 1)[1]);
        }
        return droga;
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

    private static double kierunek(double[] od, double[] doo) {
        return Math.toDegrees(Math.atan2(-(doo[0] - od[0]), doo[1] - od[1]));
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
        double[] meta = trasa.get(ostatni), przed = trasa.get(ostatni - 1);
        double doMety = odl(meta, x, z);
        boolean minieta = (x - meta[0]) * (meta[0] - przed[0]) + (z - meta[1]) * (meta[1] - przed[1]) > 0;
        if (indeks >= ostatni - 1 && (doMety < 3 || minieta)) {
            return new Klawisze(false, false, false, false, true);
        }

        double prosta = lod ? dlugoscProstej() : 0;
        double wyprzedzenie = lod
                ? Math.min(prosta > PROSTA_PATRZ ? PROSTA_PATRZ : PATRZ_MAX, PATRZ_A + predkosc * PATRZ_B)
                : Math.min(14, Math.max(5, 4 + predkosc * 8));
        int cel = indeks;
        while (cel < ostatni && odl(trasa.get(cel), x, z) < wyprzedzenie) cel++;
        double[] p = trasa.get(cel);

        double docelowy = Math.toDegrees(Math.atan2(-(p[0] - x), p[1] - z));
        if (lod && predkosc > 0.05) {
            // na lodzie lodka slizga sie bokiem, wiec celujemy z poprawka na poslizg
            double ruch = Math.toDegrees(Math.atan2(-vx, vz));
            docelowy += POSLIZG * Math.max(-60, Math.min(60, kat(docelowy - ruch)));
        }
        double blad = kat(docelowy - yaw);
        // lodka ma bezwladnosc obrotu, wiec odejmujemy to, o ile jeszcze sama sie obroci
        double korekta = blad - obrot * BEZW;

        // zaczynamy skrecac dopiero przy wyraznym bledzie, konczymy gdy prawie zerowy
        if (korekta > PROG) skret = 1;
        else if (korekta < -PROG) skret = -1;
        else if (korekta * skret < 1.5) skret = 0;

        // pelny gaz zawsze; zwalniamy tylko na lodzie przed zakretem
        double dozwolona = lod ? VMAX : 99;
        if (lod) {
            double droga = odl(trasa.get(indeks), x, z);
            for (int i = indeks; i <= ostatni && droga < 160; i++) {
                if (i > indeks) droga += odl(trasa.get(i), trasa.get(i - 1)[0], trasa.get(i - 1)[1]);
                dozwolona = Math.min(dozwolona, limit[i] + droga / HAMOWANIE);
            }
            if (prosta > PROSTA_ZAPAS) {
                dozwolona = Math.min(PROSTA_MAX, VMAX + (prosta - PROSTA_ZAPAS) / PROSTA_HAM);
            }
            dozwolona = Math.min(dozwolona, 0.3 + doMety / HAMOWANIE);
        }
        boolean przod = Math.abs(blad) < (lod ? 40 : 75) && predkosc < dozwolona;
        boolean tyl = lod && predkosc > dozwolona + 0.15;
        return new Klawisze(przod, tyl, skret < 0, skret > 0, false);
    }
}
