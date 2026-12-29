package fr.sosvdg.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Rect;
import android.media.ExifInterface;
import android.net.Uri;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Lit une très grande carte morceau par morceau, à sa définition d'origine, sans jamais la charger entière en mémoire. */
final class MapImport {
  private final Context ctx;
  private volatile Uri uri;
  private BitmapRegionDecoder dec;
  private File tmp;

  MapImport(Context c) { ctx = c; tmp = new File(c.getCacheDir(), "import.img"); }

  void picked(Uri u) { uri = u; }

  /** {"w":..,"h":..} ou {"w":0} si ce format doit passer par le chemin habituel de la page. */
  synchronized String open() {
    close();
    Uri u = uri;
    if (u == null) return "{\"w\":0}";
    try {
      try (InputStream in = ctx.getContentResolver().openInputStream(u); FileOutputStream out = new FileOutputStream(tmp)) {
        if (in == null) return "{\"w\":0}";
        byte[] b = new byte[1 << 16]; int n;
        while ((n = in.read(b)) > 0) out.write(b, 0, n);
      }
      int o = 1;
      try { o = new ExifInterface(tmp.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1); } catch (IOException e) { /* pas d'Exif */ }
      if (o > 1) { close(); return "{\"w\":0}"; }          // photo tournée : la page sait la redresser
      dec = BitmapRegionDecoder.newInstance(tmp.getPath(), false);
      if (dec == null) { close(); return "{\"w\":0}"; }
      return "{\"w\":" + dec.getWidth() + ",\"h\":" + dec.getHeight() + "}";
    } catch (Exception | OutOfMemoryError e) { close(); return "{\"w\":0}"; }
  }

  /** Une zone de l'image, en PNG (sans perte), réduite d'un facteur entier s. */
  synchronized InputStream region(int x, int y, int w, int h, int s) throws IOException {
    if (dec == null) throw new IOException("aucune carte ouverte");
    Rect r = new Rect(x, y, x + w, y + h);
    if (!r.intersect(0, 0, dec.getWidth(), dec.getHeight())) throw new IOException("hors de l'image");
    BitmapFactory.Options o = new BitmapFactory.Options();
    o.inSampleSize = Math.max(1, s);
    o.inPreferredConfig = Bitmap.Config.ARGB_8888;
    Bitmap b = dec.decodeRegion(r, o);
    if (b == null) throw new IOException("lecture impossible");
    ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 20);
    b.compress(Bitmap.CompressFormat.PNG, 100, out);
    b.recycle();
    return new ByteArrayInputStream(out.toByteArray());
  }

  synchronized void close() {
    if (dec != null) { dec.recycle(); dec = null; }
    tmp.delete();
  }
}
