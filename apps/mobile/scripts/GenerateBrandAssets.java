import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Rasterizes the ChargeShare vector mark into the platform PNGs without new dependencies. */
public class GenerateBrandAssets {
  private static final int SIZE = 1024;
  private static final int SCALE = 3;
  private static final Color FOREST = Color.decode("#173F35");
  private static final Color MINT = Color.decode("#BFE8CD");
  private static final Color GREEN = Color.decode("#70C794");
  private static final Color PALE = Color.decode("#F4F7F4");

  private static Path2D pin() {
    Path2D p = new Path2D.Double();
    p.moveTo(512, 96); p.curveTo(323, 96, 198, 235, 198, 414);
    p.curveTo(198, 573, 362, 776, 478, 916);
    p.quadTo(512, 958, 546, 916);
    p.curveTo(662, 776, 826, 573, 826, 414);
    p.curveTo(826, 235, 701, 96, 512, 96); p.closePath();
    return p;
  }

  private static Path2D bolt() {
    Path2D p = new Path2D.Double();
    p.moveTo(552, 224); p.lineTo(426, 453); p.lineTo(510, 453);
    p.lineTo(470, 610); p.lineTo(604, 379); p.lineTo(519, 379); p.closePath();
    return p;
  }

  private static BufferedImage canvas(Color background) {
    BufferedImage image = new BufferedImage(SIZE * SCALE, SIZE * SCALE, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    if (background != null) { g.setColor(background); g.fillRect(0, 0, SIZE * SCALE, SIZE * SCALE); }
    g.scale(SCALE, SCALE);
    return image;
  }

  private static void mark(Graphics2D g, double scale, Color body, Color hole, Color bolt) {
    g.translate(SIZE / 2.0, SIZE / 2.0);
    g.scale(scale, scale);
    g.translate(-SIZE / 2.0, -SIZE / 2.0);
    g.setColor(body); g.fill(pin());
    if (hole != null) { g.setColor(hole); g.fill(new Ellipse2D.Double(321, 223, 382, 382)); }
    g.setColor(bolt); g.fill(GenerateBrandAssets.bolt());
  }

  private static void save(String path, Color background, double scale, Color body, Color hole, Color bolt) throws Exception {
    BufferedImage high = canvas(background);
    Graphics2D g = high.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.scale(SCALE, SCALE); mark(g, scale, body, hole, bolt); g.dispose();
    BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
    Graphics2D down = out.createGraphics();
    down.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    down.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    down.drawImage(high, 0, 0, SIZE, SIZE, null); down.dispose();
    File file = new File(path); file.getParentFile().mkdirs();
    ImageIO.write(out, "png", file);
  }

  public static void main(String[] args) throws Exception {
    String root = "assets/images/";
    save(root + "icon.png", FOREST, 0.90, MINT, FOREST, Color.WHITE);
    save(root + "android-icon-background.png", FOREST, 1.0, FOREST, null, FOREST);
    save(root + "android-icon-foreground.png", null, 0.72, MINT, null, FOREST);
    save(root + "android-icon-monochrome.png", null, 0.72, Color.WHITE, null, Color.WHITE);
    save(root + "splash-icon.png", null, 0.72, FOREST, null, GREEN);
    save(root + "favicon.png", PALE, 0.84, FOREST, PALE, GREEN);
  }
}
