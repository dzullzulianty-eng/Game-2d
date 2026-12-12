package id.pixelFarm.game;

import android.graphics.Canvas;
import android.graphics.Paint;

/**
 * Pixel-art character renderer and lightweight 2.5D walk-cycle animator.
 *
 * Each character uses a 16x24 source grid. The renderer keeps pixel edges crisp,
 * anchors the feet to the map, and builds a four-phase alternating walk cycle
 * from separate arm and leg poses. It has no Bitmap allocations in the game loop.
 */
public final class CharacterAnimator {
    public static final int FACE_DOWN = 0;
    public static final int FACE_UP = 1;
    public static final int FACE_LEFT = 2;
    public static final int FACE_RIGHT = 3;

    private static final int GRID_W = 16;
    private static final int GRID_H = 24;
    private static final float TWO_PI = (float) (Math.PI * 2.0);

    private static final String[] BIMA = {
            ".......HH.......",
            "......hHHH......",
            ".....HHHHHH.....",
            "....HHHHhHHH....",
            "....HHSSSSHH....",
            "...HHSSSSSSHH...",
            "...HSSSSSSSSSH..",
            "....WEE..WEE....",
            "....SSSNNSSS....",
            ".....SSMMSS.....",
            "......SSSS......",
            ".....TTCCCC.....",
            "..LLLLTTTTLLLL..",
            "..LLLLTttTLLLL..",
            "...LLTTuTTTLL...",
            "....TTTTTTTT....",
            "....TTTBBTTT....",
            "....PPPPPPPP....",
            "....PPPPPPPP....",
            ".....PPppPP.....",
            ".....PP..PP.....",
            ".....AA..AA.....",
            "....Dd..Dd......",
            "....DDDDDDDD...."
    };

    private static final String[] SARU = {
            "......HHHH......",
            ".....hHHHHH.....",
            "....RRHHHHHH....",
            "...HHHHHHHHHH...",
            "...HHSSSSSSHH...",
            "...HHSSSSSSHH...",
            "...HSSSSSSSSSH..",
            "....WEE..WEE....",
            "....SSSNNSSS....",
            ".....SSMMSS.....",
            "...H..SSSS..H...",
            ".....TTCCCC.....",
            "H.LLLLTTTTLLLL.H",
            "H.LLLLTttTLLLL.H",
            ".H.LLTTuTTTLL.H.",
            "..H.TTTTTTTT.H..",
            "...H.TTBBTT.H...",
            "...HPPPPPPPPH...",
            "...HPPPPPPPPH...",
            ".....PPppPP.....",
            ".....PP..PP.....",
            ".....AA..AA.....",
            "....Dd..Dd......",
            "....DDDDDDDD...."
    };

    private CharacterAnimator() {
        // Utility class.
    }

    /**
     * Draws one player. walkPhase is measured in radians and advances while moving.
     * The caller owns movement and world coordinates; this class only renders.
     */
    public static void draw(Canvas canvas, Paint paint, float tileSize,
                            float centerX, float feetY, boolean female,
                            String displayName, int facing, boolean moving,
                            float walkPhase) {
        if (canvas == null || paint == null) return;

        int safeFacing = facing >= FACE_DOWN && facing <= FACE_RIGHT ? facing : FACE_DOWN;
        String[] sprite = female ? SARU : BIMA;

        // One source pixel is one twelfth of a ground tile, keeping the art crisp
        // and the character close to two tiles tall on common phone resolutions.
        float pixel = Math.max(1.15f, tileSize / 12f);
        float spriteWidth = GRID_W * pixel;
        float spriteHeight = GRID_H * pixel;
        float left = centerX - spriteWidth * 0.5f;
        float feet = feetY;

        float phase = moving ? walkPhase : 0f;
        float stride = moving ? (float) Math.sin(phase) : 0f;
        float bodyBob = moving ? Math.abs((float) Math.sin(phase * 2f)) * pixel * 0.20f : 0f;
        float armSwing = moving ? (float) Math.sin(phase) * pixel * 0.72f : 0f;
        float bodyTop = feet - spriteHeight + bodyBob;

        // The oval is intentionally anti-aliased; the sprite pixels below are not.
        paint.setAntiAlias(true);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x660D2418);
        canvas.drawOval(left + pixel * 2.2f, feet - pixel * 0.95f,
                left + spriteWidth - pixel * 2.2f, feet + pixel * 0.30f, paint);
        paint.setAntiAlias(false);

        boolean mirror = safeFacing == FACE_LEFT;

        // Draw head, torso, sleeves and upper trousers. Lower legs are rendered
        // separately so each foot can lift and move independently.
        for (int row = 0; row < 20; row++) {
            String line = sprite[row];
            for (int sourceCol = 0; sourceCol < GRID_W; sourceCol++) {
                char symbol = line.charAt(sourceCol);
                if (symbol == '.') continue;

                if (isHiddenFarEye(safeFacing, row, sourceCol)) continue;

                int outputCol = mirror ? GRID_W - 1 - sourceCol : sourceCol;
                int color = pixelColor(symbol, female, safeFacing, row, sourceCol);
                if (color == 0) continue;

                float offsetX = 0f;
                float offsetY = bodyBob;
                if (moving && symbol == 'L' && row >= 12 && row <= 15) {
                    // Arms swing opposite one another as the legs alternate.
                    offsetY += sourceCol < 8 ? armSwing : -armSwing;
                }
                if (moving && female && symbol == 'H' && row >= 11 && row <= 16) {
                    // Saru's loose side locks lag slightly behind the body.
                    offsetX = (float) Math.sin(phase - 0.55f) * pixel * 0.30f;
                }

                drawPixel(canvas, paint,
                        left + outputCol * pixel + offsetX,
                        bodyTop + row * pixel + offsetY,
                        pixel, color);
            }
        }

        drawAnimatedLeg(canvas, paint, left, feet, pixel,
                mirror ? 9f : 5f, stride, female);
        drawAnimatedLeg(canvas, paint, left, feet, pixel,
                mirror ? 5f : 9f, -stride, female);

        // Name label with a small shadow so it stays legible above the sprite.
        paint.setAntiAlias(true);
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(Math.max(10f, tileSize * 0.52f));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setShadowLayer(2f, 1f, 1f, 0xCC17251B);
        canvas.drawText(displayName == null ? "" : displayName,
                centerX, bodyTop - pixel * 1.7f, paint);
        paint.clearShadowLayer();
        paint.setAntiAlias(false);
    }

    private static boolean isHiddenFarEye(int facing, int row, int col) {
        if (facing != FACE_LEFT && facing != FACE_RIGHT) return false;
        // The sprite is mirrored for left-facing movement. Keep the eye nearest
        // the direction of travel and remove the far eye for a clean profile.
        return row == 7 && col >= 4 && col <= 6;
    }

    private static int pixelColor(char symbol, boolean female, int facing,
                                  int row, int col) {
        if (facing == FACE_UP && row >= 4 && row <= 10) {
            // Rear head view: hide all facial features and show the back of the hair.
            if (symbol == 'S' || symbol == 'W' || symbol == 'E'
                    || symbol == 'N' || symbol == 'M') {
                return female ? 0xFF4C2928 : 0xFF30231F;
            }
        }

        switch (symbol) {
            case 'H': return female ? 0xFF4C2928 : 0xFF30231F;
            case 'h': return female ? 0xFF805044 : 0xFF6A4735;
            case 'R': return 0xFFEA86A0;
            case 'S': return 0xFFF2BD91;
            case 's': return 0xFFD8946E;
            case 'W': return 0xFFFFF8E9;
            case 'E': return 0xFF29212A;
            case 'N': return 0xFFB96F5B;
            case 'M': return 0xFF923D50;
            case 'T': return female ? 0xFFC45F78 : 0xFF397EB5;
            case 't': return female ? 0xFFF08EA3 : 0xFF72B7E3;
            case 'u': return female ? 0xFF8E3F59 : 0xFF244E7A;
            case 'L': return female ? 0xFFAD4E69 : 0xFF2D6598;
            case 'C': return 0xFFFFE9C5;
            case 'B': return 0xFFFFD46B;
            case 'P': return female ? 0xFF51445F : 0xFF34445F;
            case 'p': return female ? 0xFF392E49 : 0xFF243149;
            case 'A': return 0xFFE6A77E;
            case 'D': return 0xFF49352C;
            case 'd': return 0xFFC18A58;
            case 'q': return 0xFFE3B77E;
            default: return 0;
        }
    }

    private static void drawAnimatedLeg(Canvas canvas, Paint paint,
                                        float left, float feet, float pixel,
                                        float baseColumn, float legStride,
                                        boolean female) {
        // Four recognizable gait phases emerge from the alternating sine poses:
        // contact, passing, opposite contact, passing.
        float xOffset = legStride * pixel * 0.88f;
        float lift = Math.max(0f, legStride) * pixel * 1.30f;
        float x = left + baseColumn * pixel + xOffset;
        float y = feet - GRID_H * pixel - lift;

        int trouser = female ? 0xFF51445F : 0xFF34445F;
        int trouserShade = female ? 0xFF392E49 : 0xFF243149;

        // Two-pixel trouser leg, with a shaded outer pixel for volume.
        drawOutlinedBlock(canvas, paint, x, y + pixel * 20f,
                pixel * 2.45f, pixel * 1.95f, trouser);
        drawPixel(canvas, paint, x + pixel * 1.72f, y + pixel * 20.15f,
                pixel * 0.62f, trouserShade);

        // Bare ankle remains visibly separate from the trouser cuff.
        drawOutlinedBlock(canvas, paint, x + pixel * 0.28f, y + pixel * 21.85f,
                pixel * 1.90f, pixel * 0.95f, 0xFFE6A77E);

        // Sandal: dark sole, warm upper, and a diagonal-looking pixel strap.
        drawOutlinedBlock(canvas, paint, x - pixel * 0.35f, y + pixel * 23.05f,
                pixel * 3.05f, pixel * 0.72f, 0xFF49352C);
        drawOutlinedBlock(canvas, paint, x + pixel * 0.18f, y + pixel * 22.62f,
                pixel * 2.05f, pixel * 0.48f, 0xFFC18A58);
        drawPixel(canvas, paint, x + pixel * 1.48f, y + pixel * 22.66f,
                pixel * 0.55f, 0xFFE3B77E);
    }

    private static void drawOutlinedBlock(Canvas canvas, Paint paint,
                                          float x, float y, float width,
                                          float height, int color) {
        float outline = Math.max(0.45f, Math.min(width, height) * 0.08f);
        paint.setColor(0xFF29232A);
        canvas.drawRect(x - outline, y - outline,
                x + width + outline, y + height + outline, paint);
        paint.setColor(color);
        canvas.drawRect(x, y, x + width, y + height, paint);
    }

    private static void drawPixel(Canvas canvas, Paint paint,
                                  float x, float y, float size, int color) {
        // Integer-aligned edges prevent blurry half-pixel seams on Canvas.
        int left = Math.round(x);
        int top = Math.round(y);
        int right = Math.max(left + 1, Math.round(x + size));
        int bottom = Math.max(top + 1, Math.round(y + size));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawRect(left, top, right, bottom, paint);
    }
}
