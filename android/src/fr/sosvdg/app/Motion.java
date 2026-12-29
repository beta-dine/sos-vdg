package fr.sosvdg.app;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import java.util.Locale;

/** Lit les capteurs du téléphone et les transmet à la page. Se rabat sur ce qui existe. */
final class Motion implements SensorEventListener {
  interface Sink { void js(String code); }

  private final SensorManager sm;
  private final Sink sink;
  private final Sensor accel, gyro, mag, game, abs;
  private final boolean ownCompass;     // boussole calculée ici, faute de capteur combiné
  private final float[] r = new float[9], g = new float[3], m = new float[3];
  private boolean hasG, hasM, running;
  private int magAcc = -1;
  private final Heading.Resampler rs = new Heading.Resampler();
  private final StringBuilder acc = new StringBuilder();
  private double rel = Double.NaN, north = Double.NaN;
  private long lastSend = 0;

  Motion(Context c, Sink s) {
    sink = s;
    sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
    accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
    mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
    Sensor gy = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
    if (gy != null) { // certains téléphones annoncent un faux gyroscope, déduit de la boussole
      String n = (gy.getName() + " " + gy.getVendor()).toLowerCase(Locale.ROOT);
      if (n.contains("virtual") || n.contains("pseudo") || n.contains("fake")) gy = null;
    }
    gyro = gy;
    game = gyro == null ? null : sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
    Sensor a = null;
    if (mag != null) {
      if (gyro != null) a = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
      if (a == null) a = sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR);
    }
    abs = a;
    ownCompass = mag != null && abs == null && accel != null;
  }

  String info() {
    return "{\"accel\":" + (accel != null) + ",\"gyro\":" + (game != null) + ",\"compass\":" + (abs != null || ownCompass) + "}";
  }

  void start() {
    if (running) return;
    running = true;
    hasG = hasM = false; rel = north = Double.NaN; acc.setLength(0); rs.reset();
    reg(accel, 16667); reg(game, 20000); reg(abs, 40000);
    reg(mag, 100000);   // donne aussi la qualité de la boussole
    sink.js("window.SOSN&&SOSN.restart()");
  }
  private void reg(Sensor s, int us) { if (s != null) sm.registerListener(this, s, us); }

  void stop() { if (running) { running = false; sm.unregisterListener(this); } }

  @Override public void onSensorChanged(SensorEvent e) {
    if (e.sensor == accel) {
      rs.add(e.timestamp, e.values[0], e.values[1], e.values[2], (x, y, z) -> {
        if (acc.length() > 0) acc.append(',');
        acc.append(num(x)).append(',').append(num(y)).append(',').append(num(z));
      });
      for (int i = 0; i < 3; i++) g[i] = hasG ? g[i] + (e.values[i] - g[i]) * 0.1f : e.values[i];
      hasG = true;
    } else if (e.sensor == mag) {
      if (ownCompass) {
        for (int i = 0; i < 3; i++) m[i] = hasM ? m[i] + (e.values[i] - m[i]) * 0.3f : e.values[i];
        hasM = true;
        if (hasG && SensorManager.getRotationMatrix(r, null, g, m)) north = Heading.fromMatrix(r);
      }
      if (e.accuracy != magAcc) { magAcc = e.accuracy; sink.js("SOSN.accuracy(" + magAcc + ")"); }
    } else if (e.sensor == game) {
      rot(e); rel = Heading.fromMatrix(r);
    } else if (e.sensor == abs) {
      rot(e); north = Heading.fromMatrix(r);
    }
    flush(e.timestamp);
  }

  private void rot(SensorEvent e) {
    float[] v = e.values;
    if (v.length > 4) { v = new float[4]; System.arraycopy(e.values, 0, v, 0, 4); }  // certains Samsung refusent 5 valeurs
    SensorManager.getRotationMatrixFromVector(r, v);
  }

  /** Environ 30 envois par seconde vers la page, avec toutes les mesures accumulées. */
  private void flush(long t) {
    if (t >= lastSend && t - lastSend < 33000000L) return;
    lastSend = t;
    sink.js("SOSN.sense([" + acc + "]," + deg(rel) + "," + deg(north) + "," + rs.last / 1000000 + ")");
    acc.setLength(0); rel = north = Double.NaN;
  }
  private static String num(float f) { return Float.isNaN(f) || Float.isInfinite(f) ? "0" : String.format(Locale.ROOT, "%.3f", f); }
  private static String deg(double d) { return Double.isNaN(d) ? "null" : String.format(Locale.ROOT, "%.2f", d); }

  @Override public void onAccuracyChanged(Sensor s, int a) {}
}
