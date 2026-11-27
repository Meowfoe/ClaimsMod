package dev.maddie.chunkclaims.claim;

import java.util.Collection;

/** The claim colour palette, plus a couple of colour helpers for drawing. */
public final class ClaimColors {

    public static final int[] PALETTE = {
            0x4FC3F7, // sky
            0x81C784, // moss
            0xFFB74D, // amber
            0xE57373, // coral
            0xBA68C8, // orchid
            0x4DD0E1, // teal
            0xFFF176, // straw
            0xF06292, // rose
            0xAED581, // lime
            0x9575CD, // iris
            0xFF8A65, // clay
            0x64B5F6, // cornflower
            0xA1887F, // taupe
            0x4DB6AC, // jade
            0xDCE775, // chartreuse
            0x90A4AE, // slate
    };

    private ClaimColors() {
    }

    /** The palette colour this owner uses least, so separate claims look different. */
    public static int nextColorFor(Collection<Claim> ownedClaims) {
        int best = PALETTE[0];
        int bestCount = Integer.MAX_VALUE;
        for (int color : PALETTE) {
            int count = 0;
            for (Claim claim : ownedClaims) {
                if (claim.getColor() == color) {
                    count++;
                }
            }
            if (count < bestCount) {
                best = color;
                bestCount = count;
            }
        }
        return best;
    }

    public static boolean isInPalette(int rgb) {
        for (int color : PALETTE) {
            if (color == (rgb & 0xFFFFFF)) {
                return true;
            }
        }
        return false;
    }

    /** Blends towards white by {@code amount} (0 to 1). */
    public static int lighten(int rgb, float amount) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        r = Math.round(r + (255 - r) * amount);
        g = Math.round(g + (255 - g) * amount);
        b = Math.round(b + (255 - b) * amount);
        return (r << 16) | (g << 8) | b;
    }
}
