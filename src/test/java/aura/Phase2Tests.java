package aura;

import aura.activity.GalleryStore;
import aura.activity.SketchHistory;
import aura.activity.SketchOp;
import aura.activity.SketchOp.Tool;
import aura.activity.SketchRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// ------------------------------------------------------------ Sketch history

class SketchHistoryTest {

    private static SketchOp dot(int id) {
        return SketchOp.polyline(Tool.PEN, 0xFF000000 | id, 4, 1.0, new double[]{id}, new double[]{0});
    }

    @Test void commitUndoRedoRoundTrip() {
        SketchHistory h = new SketchHistory();
        assertFalse(h.canUndo());
        assertFalse(h.canRedo());
        h.commit(dot(1));
        h.commit(dot(2));
        assertEquals(2, h.size());

        assertTrue(h.undo());
        assertEquals(1, h.size());
        assertTrue(h.canRedo());
        assertTrue(h.undo());
        assertEquals(0, h.size());
        assertFalse(h.undo(), "nothing left to undo");

        assertTrue(h.redo());
        assertTrue(h.redo());
        assertEquals(2, h.size());
        assertFalse(h.redo(), "nothing left to redo");
    }

    @Test void newCommitClearsRedoStack() {
        SketchHistory h = new SketchHistory();
        h.commit(dot(1));
        h.undo();
        assertTrue(h.canRedo());
        h.commit(dot(9));
        assertFalse(h.canRedo(), "drawing again discards the undone future");
        assertEquals(1, h.size());
        assertEquals(0xFF000009, h.ops().get(0).getArgb());
    }

    @Test void undoIsUnlimitedForHundredsOfStrokes() {
        SketchHistory h = new SketchHistory();
        for (int i = 0; i < 500; i++) h.commit(dot(i));
        assertEquals(500, h.size());
        int undone = 0;
        while (h.undo()) undone++;
        assertEquals(500, undone, "every stroke is individually undoable");
        assertEquals(0, h.size());
        int redone = 0;
        while (h.redo()) redone++;
        assertEquals(500, redone, "and individually redoable");
    }

    @Test void clearIsUndoable() {
        SketchHistory h = new SketchHistory();
        h.commit(dot(1));
        h.commit(dot(2));
        h.clear();
        assertTrue(h.isEmpty());
        assertTrue(h.undo(), "undoing Clear restores the drawing");
        assertEquals(2, h.size());
    }

    @Test void opsReturnsAnImmutableSnapshot() {
        SketchHistory h = new SketchHistory();
        h.commit(dot(1));
        List<SketchOp> snapshot = h.ops();
        assertThrows(UnsupportedOperationException.class, () -> snapshot.add(dot(2)));
        h.commit(dot(2));
        assertEquals(1, snapshot.size(), "old snapshots do not grow");
        assertEquals(2, h.size());
    }
}

// ------------------------------------------------------------- SketchOp model

class SketchOpTest {

    @Test void polylineDefensivelyCopiesPoints() {
        double[] xs = {1, 2, 3};
        double[] ys = {4, 5, 6};
        SketchOp op = SketchOp.polyline(Tool.PEN, 0xFFFF0000, 5, 0.5, xs, ys);
        xs[0] = 99;
        assertEquals(1, op.getXs()[0], "mutating the source must not change the op");
        assertEquals(3, op.pointCount());
        assertEquals(1, op.x1());
        assertEquals(3, op.x2());
    }

    @Test void polylineRejectsBadInput() {
        assertThrows(IllegalArgumentException.class,
                () -> SketchOp.polyline(Tool.PEN, 0, 4, 1, new double[]{1}, new double[]{1, 2}));
        assertThrows(IllegalArgumentException.class,
                () -> SketchOp.polyline(Tool.PEN, 0, 4, 1, new double[]{}, new double[]{}));
    }

    @Test void shapeFactoryOnlyAcceptsShapeTools() {
        SketchOp line = SketchOp.shape(Tool.RECT, 0xFF00FF00, 3, 1, 10, 10, 50, 40);
        assertEquals(Tool.RECT, line.getTool());
        assertEquals(10, line.x1());
        assertEquals(50, line.x2());
        assertThrows(IllegalArgumentException.class,
                () -> SketchOp.shape(Tool.PEN, 0, 3, 1, 0, 0, 1, 1));
    }

    @Test void auraOpStoresPaletteDefensively() {
        int[] palette = {0xFF111111, 0xFF222222};
        SketchOp op = SketchOp.aura(8, 1.0, new double[]{1}, new double[]{2}, palette);
        palette[0] = 0;
        assertEquals(0xFF111111, op.getPalette()[0]);
        assertEquals(Tool.AURA, op.getTool());
        assertThrows(IllegalArgumentException.class,
                () -> SketchOp.polyline(Tool.AURA, 0, 4, 1, null, null));
    }
}

// -------------------------------------------------------------- SketchRenderer

class SketchRendererTest {

    private static BufferedImage newDoc(int w, int h) {
        return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    }

    private static Graphics2D graphics(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setComposite(java.awt.AlphaComposite.SrcOver);
        return g;
    }

    @Test void penDrawsItsColourOnTheDocument() {
        BufferedImage doc = newDoc(100, 100);
        Graphics2D g = graphics(doc);
        SketchRenderer.render(g, List.of(
                SketchOp.polyline(Tool.PEN, 0xFFFF0000, 6, 1.0,
                        new double[]{10, 40, 80}, new double[]{10, 40, 80})), 100, 100, false);
        g.dispose();
        int pixel = doc.getRGB(40, 40);
        assertEquals(0xFFFF0000, pixel, "stroke passes through the midpoint");
        assertEquals(0, doc.getRGB(5, 95) >>> 24, "untouched area stays transparent");
    }

    @Test void eraserPunchesTransparency() {
        BufferedImage doc = newDoc(60, 60);
        Graphics2D g = graphics(doc);
        g.setColor(new java.awt.Color(0, 255, 0, 255));
        g.fillRect(0, 0, 60, 60);
        g.dispose();
        assertEquals(255, doc.getRGB(30, 30) >>> 24);

        Graphics2D g2 = graphics(doc);
        SketchRenderer.render(g2, List.of(
                SketchOp.polyline(Tool.ERASER, 0xFF000000, 10, 1.0,
                        new double[]{20, 40}, new double[]{30, 30})), 60, 60, false);
        g2.dispose();
        assertEquals(0, doc.getRGB(30, 30) >>> 24, "eraser clears to transparent");
        assertEquals(255, doc.getRGB(5, 5) >>> 24, "outside the stroke stays painted");
    }

    @Test void opacityReducesStrokeAlpha() {
        BufferedImage full = newDoc(50, 50);
        Graphics2D g1 = graphics(full);
        SketchRenderer.render(g1, List.of(
                SketchOp.polyline(Tool.PEN, 0xFF0000FF, 8, 1.0, new double[]{10, 40}, new double[]{25, 25})),
                50, 50, false);
        g1.dispose();

        BufferedImage half = newDoc(50, 50);
        Graphics2D g2 = graphics(half);
        SketchRenderer.render(g2, List.of(
                SketchOp.polyline(Tool.PEN, 0xFF0000FF, 8, 0.5, new double[]{10, 40}, new double[]{25, 25})),
                50, 50, false);
        g2.dispose();

        int aFull = full.getRGB(25, 25) >>> 24;
        int aHalf = half.getRGB(25, 25) >>> 24;
        assertTrue(aHalf < aFull, "50% opacity must be lighter than 100% (" + aHalf + " vs " + aFull + ")");
        assertTrue(aFull > 200);
    }

    @Test void shapeToolsDrawInsideBounds() {
        BufferedImage doc = newDoc(80, 80);
        Graphics2D g = graphics(doc);
        SketchRenderer.render(g, List.of(
                SketchOp.shape(Tool.RECT, 0xFFFFFF00, 2, 1, 10, 10, 60, 60),
                SketchOp.shape(Tool.ELLIPSE, 0xFFFF00FF, 2, 1, 20, 20, 70, 70),
                SketchOp.shape(Tool.LINE, 0xFF00FFFF, 2, 1, 0, 0, 79, 79)), 80, 80, false);
        g.dispose();
        boolean anyDrawn = false;
        for (int x = 0; x < 80 && !anyDrawn; x++) {
            for (int y = 0; y < 80; y++) {
                if ((doc.getRGB(x, y) >>> 24) > 0) { anyDrawn = true; break; }
            }
        }
        assertTrue(anyDrawn, "shape ops painted pixels");
    }

    @Test void gridOverlayAddsGuidePixelsWithoutTouchingOps() {
        BufferedImage withGrid = newDoc(90, 90);
        Graphics2D g1 = graphics(withGrid);
        SketchRenderer.render(g1, List.of(), 90, 90, true);
        g1.dispose();
        assertTrue((withGrid.getRGB(SketchRenderer.GRID_STEP, 45) >>> 24) > 0, "grid line at x=40");

        BufferedImage noGrid = newDoc(90, 90);
        Graphics2D g2 = graphics(noGrid);
        SketchRenderer.render(g2, List.of(), 90, 90, false);
        g2.dispose();
        assertEquals(0, noGrid.getRGB(SketchRenderer.GRID_STEP, 45) >>> 24, "no grid when disabled");
    }

    @Test void auraBrushPaintsPaletteColours() {
        BufferedImage doc = newDoc(120, 60);
        Graphics2D g = graphics(doc);
        SketchRenderer.render(g, List.of(
                SketchOp.aura(6, 1.0, new double[]{20, 60, 100}, new double[]{30, 30, 30},
                        new int[]{0xFFFF0000, 0xFF00FF00, 0xFF0000FF})), 120, 60, false);
        g.dispose();
        boolean anyPainted = false;
        for (int x = 0; x < 120 && !anyPainted; x++) {
            if ((doc.getRGB(x, 30) >>> 24) > 0) anyPainted = true;
        }
        assertTrue(anyPainted, "aura trail painted");
    }
}

// -------------------------------------------------------------- GalleryStore

class GalleryStoreTest {

    @TempDir
    Path dir;

    private static BufferedImage image10x10() {
        return new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
    }

    @Test void fileNameForSanitisesAndStamps() {
        String name = GalleryStore.fileNameFor("My Cool Sketch!", 12345L);
        assertEquals("My_Cool_Sketch_-12345.png", name);
        assertEquals("sketch-1.png", GalleryStore.fileNameFor("   ", 1), "blank title falls back");
        assertEquals("sketch-2.png", GalleryStore.fileNameFor(null, 2));
        assertTrue(GalleryStore.fileNameFor("../evil\\name", 3).endsWith(".png"));
        assertFalse(GalleryStore.fileNameFor("../evil", 4).contains(".."), "no path traversal");
        assertTrue(GalleryStore.fileNameFor("x".repeat(200), 5).length() <= 65, "long names are capped");
    }

    @Test void saveListDeleteRoundTrip() throws IOException {
        GalleryStore store = new GalleryStore(dir);
        assertTrue(store.list().isEmpty(), "no gallery yet");

        Path a = store.save(image10x10(), "Sunset");
        Path b = store.save(image10x10(), "Waves");
        assertTrue(Files.exists(a));
        assertTrue(a.getFileName().toString().startsWith("Sunset-"));
        assertEquals(2, store.list().size());

        assertTrue(store.delete(a));
        assertFalse(Files.exists(a));
        assertEquals(1, store.list().size());
        assertFalse(store.delete(a), "second delete reports false");
    }

    @Test void deleteRefusesFilesOutsideTheGallery() throws IOException {
        GalleryStore store = new GalleryStore(dir);
        Path outside = dir.resolve("important.png");
        Files.write(outside, new byte[]{1, 2, 3});
        assertFalse(store.delete(outside), "path traversal is refused");
        assertTrue(Files.exists(outside));
    }

    @Test void listIgnoresNonPngAndEmptyFiles() throws IOException {
        GalleryStore store = new GalleryStore(dir);
        Files.createDirectories(store.getDir());
        Files.write(store.getDir().resolve("notes.txt"), new byte[]{1});
        Files.write(store.getDir().resolve("empty.png"), new byte[]{});
        store.save(image10x10(), "real");
        List<Path> files = store.list();
        assertEquals(1, files.size());
        assertTrue(files.get(0).getFileName().toString().endsWith(".png"));
    }

    @Test void savingNullImageFailsWithReadableError() {
        GalleryStore store = new GalleryStore(dir);
        IOException ex = assertThrows(IOException.class, () -> store.save(null, "x"));
        assertTrue(ex.getMessage().contains("empty"));
    }

    @Test void pngWrittenByStoreCanBeReadBack() throws IOException {
        GalleryStore store = new GalleryStore(dir);
        BufferedImage original = image10x10();
        original.setRGB(3, 3, 0xFF123456);
        Path file = store.save(original, "roundtrip");
        BufferedImage read = ImageIO.read(file.toFile());
        assertNotNull(read);
        assertEquals(0xFF123456, read.getRGB(3, 3));
    }
}
