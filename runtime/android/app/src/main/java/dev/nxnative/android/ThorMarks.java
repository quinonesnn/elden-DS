package dev.nxnative.android;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/**
 * The item map's pins: a badge whose shape says what kind of thing it is, with a drawing on it. All drawn here as lines, so nothing of the game's or another map's art is in
 * them. A drawing is in a box of 24, parts apart by ';': P a shape, Q a shape cut out (the badge's dark), O a dot, K a dot cut out
 */
final class ThorMarks {
    static final int MERCHANT = 11;   // a person who sells: drawn as a coin
    /** By ThorItems' categories, then the merchant */
    static final String[] ART = {
        "P 12,2 17,10 18,15 15,20 12,21 9,20 6,15 7,10;Q 11,9 13,9 13,18 11,18;Q 8,12 11,14 11,16 8,14;Q 16,12 13,14 13,16 16,14",   // upgrades: a seed
        "P 19,2 22,2 22,5 11,16 8,13;P 4,12 6,10 14,18 12,20;P 6,16 8,18 4,22 2,20",                                                  // weapons: a sword
        "P 12,2 18,5 20,11 20,21 15,21 14,15 10,15 9,21 4,21 4,11 6,5;Q 7,10 17,10 17,12 7,12;Q 11,12 13,12 13,15 11,15",             // armor: a helm
        "P 5,2 7,2 12,9 17,2 19,2 13,11 11,11;O 12,16 6;K 12,16 2.8",                                                                 // talismans: a pendant
        "P 13,1 14,7 19,11 19,17 15,22 9,22 5,17 6,11 9,13 9,7;Q 12,12 15,16 14,19 10,19 9,16",                                       // ashes of war: a flame
        "P 12,1 14.5,9.5 23,12 14.5,14.5 12,23 9.5,14.5 1,12 9.5,9.5;K 12,12 2",                                                      // spells: a star
        "P 8,3 16,3 14,8 19,12 21,17 18,21 6,21 3,17 5,12 10,8;Q 8,8 16,8 16,10 8,10",                                                // items: a pouch
        "P 12,1 15,8 14,11 17,9 17,14 14,18 10,18 7,14 7,9 10,11 9,7;P 5,19 19,19 21,22 3,22",                                        // graces: a flame on its seat
        "P 2,2 7,7 5,10;P 22,2 17,7 19,10;P 8,5 16,5 20,9 20,14 17,17 17,22 7,22 7,17 4,14 4,9;K 9,12 2.4;K 15,12 2.4;Q 12,14 13.5,17 10.5,17;Q 9.5,19 10.5,19 10.5,22 9.5,22;Q 13.5,19 14.5,19 14.5,22 13.5,22",   // bosses: a horned skull
        "P 5,3 8,3 8,6 10,6 10,3 14,3 14,6 16,6 16,3 19,3 19,9 17,10 18,22 6,22 7,10 5,9;Q 10,22 10,17 12,15 14,17 14,22",            // places: a tower
        "P 12,1 17,4 18,10 15,13 21,17 22,23 2,23 3,17 9,13 6,10 7,4;Q 12,5 15,8 14,12 10,12 9,8",                                    // NPCs: a hooded figure
        "O 12,12 10;K 12,12 7;P 12,7 16,12 12,17 8,12",                                                                               // merchants: a coin
    };
    private static final Path path = new Path();

    /** The badge's outline: round for what can be carried off, a diamond for a boss, a square for a place, a six-sided one for a person; a grace has none */
    private static void badge(int kind, float x, float y, float r, Path to) {
        to.reset();
        int sides = kind == ThorItems.BOSS ? 4 : kind == ThorItems.PLACE ? 4 : kind == ThorItems.PERSON || kind == MERCHANT ? 6 : 0;
        if (sides == 0) { to.addCircle(x, y, r, Path.Direction.CW); return; }
        double turn = kind == ThorItems.PLACE ? Math.PI / 4 : -Math.PI / 2;
        float far = kind == ThorItems.BOSS ? r * 1.3f : r * 1.12f;
        for (int i = 0; i < sides; i++) {
            double a = turn + i * 2 * Math.PI / sides;
            float px = x + (float) Math.cos(a) * far, py = y + (float) Math.sin(a) * far;
            if (i == 0) to.moveTo(px, py); else to.lineTo(px, py);
        }
        to.close();
    }

    private static void drawing(Canvas g, Paint fill, int kind, float x, float y, float size, int ink, int cut) {
        float k = size / 24, l = x - size / 2, t = y - size / 2;
        for (String part : ART[kind].split(";")) {
            char what = part.charAt(0);
            fill.setColor(what == 'P' || what == 'O' ? ink : cut);
            String[] p = part.substring(2).split(" ");
            if (what == 'O' || what == 'K') {
                String[] c = p[0].split(",");
                g.drawCircle(l + Float.parseFloat(c[0]) * k, t + Float.parseFloat(c[1]) * k, Float.parseFloat(p[1]) * k, fill);
                continue;
            }
            path.reset();
            for (int i = 0; i < p.length; i++) {
                int comma = p[i].indexOf(',');
                float px = l + Float.parseFloat(p[i].substring(0, comma)) * k, py = t + Float.parseFloat(p[i].substring(comma + 1)) * k;
                if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
            }
            path.close();
            g.drawPath(path, fill);
        }
    }

    /** A pin of this kind and color, r its badge's size. done: greyed, with a tick */
    static void draw(Canvas g, Paint fill, int kind, float x, float y, float r, int color, boolean done) {
        int dark = 0xFF17140F, grey = 0xFF6A665E;
        if (kind == ThorItems.GRACE) {   // no badge: the flame itself, with a glow when lit
            if (!done) { fill.setColor(0xB0000000); g.drawCircle(x, y, r, fill); } else { fill.setColor(color & 0xFFFFFF | 0x50000000); g.drawCircle(x, y, r * 1.35f, fill); }
            drawing(g, fill, kind, x, y, r * 2, done ? color : 0xFF9C988E, dark);
            return;
        }
        badge(kind, x, y, r + r * 0.18f, path); fill.setColor(dark); g.drawPath(path, fill);
        int face = done ? grey : color;
        badge(kind, x, y, r, path); fill.setColor(face); g.drawPath(path, fill);
        drawing(g, fill, kind, x, y, r * (kind == ThorItems.BOSS ? 1.45f : 1.4f), kind == ThorItems.BOSS ? 0xFFFFF4E0 : dark, face);
        if (done) { fill.setColor(dark); g.drawCircle(x + r * 0.75f, y + r * 0.75f, r * 0.55f, fill); fill.setColor(0xFF8FD17A); g.drawCircle(x + r * 0.75f, y + r * 0.75f, r * 0.38f, fill); }
    }
}
