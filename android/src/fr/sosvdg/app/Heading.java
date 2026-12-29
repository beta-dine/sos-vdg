package fr.sosvdg.app;

/** Calcul du cap et rééchantillonnage, sans dépendance à Android (testable seul). */
final class Heading {
  private Heading() {}

  /** Cap (0 = axe Y du repère, sens horaire) à partir d'une matrice de rotation téléphone vers monde (3x3).
   *  On additionne le haut de l'écran et la direction du dos du téléphone : le cap reste juste
   *  que le téléphone soit à plat, incliné ou presque vertical. NaN si indéfini. */
  static double fromMatrix(float[] r) {
    double e = r[1] - r[2], n = r[4] - r[5];
    if (e * e + n * n < 0.01) return Double.NaN;
    return (Math.toDegrees(Math.atan2(e, n)) + 360) % 360;
  }

  /** Ramène l'accéléromètre à 60 mesures par seconde, quel que soit le téléphone : le compteur de pas est réglé pour ça. */
  static final class Resampler {
    static final long STEP = 1000000000L / 60;
    private long t0 = 0, next = 0;
    long last = 0;                 // instant de la dernière mesure fournie, en ns
    private float x0, y0, z0;
    interface Out { void sample(float x, float y, float z); }
    void reset() { t0 = 0; }
    void add(long t, float x, float y, float z, Out out) {
      if (t0 == 0 || t - t0 > 500000000L) { next = t; }
      else if (t <= t0) return;
      while (next <= t) {
        float f = t0 == 0 || next < t0 || t == t0 || t - t0 > 500000000L ? 1f : (float) ((next - t0) / (double) (t - t0));
        out.sample(x0 + (x - x0) * f, y0 + (y - y0) * f, z0 + (z - z0) * f);
        last = next;
        next += STEP;
      }
      t0 = t; x0 = x; y0 = y; z0 = z;
    }
  }
}
