package id.pixelFarm.game;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Bima-only pixel renderer with an interpolated eight-pose walk cycle. */
public final class CharacterAnimator {
    public static final int FACE_DOWN = 0;
    public static final int FACE_UP = 1;
    public static final int FACE_LEFT = 2;
    public static final int FACE_RIGHT = 3;

    private static final int GRID_W = 16;
    private static final int GRID_H = 24;
    private static final int WALK_FRAMES = 8;
    private static final float TWO_PI = (float) (Math.PI * 2.0);
    private static final int OUTLINE = 0xFF29232A;

    // Bima: hair, face, eyes, collar, blue work shirt, navy trousers and sandals.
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

    private CharacterAnimator() { }

    public static void draw(Canvas canvas, Paint paint, float tileSize,
                            float centerX, float feetY, String displayName,
                            int facing, boolean moving, float walkPhase) {
        if (canvas == null || paint == null) return;

        int direction = facing >= FACE_DOWN && facing <= FACE_RIGHT ? facing : FACE_DOWN;
        float pixel = Math.max(1.2f, tileSize / 12f);
        float spriteWidth = GRID_W * pixel;
        float spriteHeight = GRID_H * pixel;
        float left = centerX - spriteWidth * 0.5f;
        float phase = moving ? walkPhase : 0f;
        float stride = moving ? sampleEightFrameCurve(phase) : 0f;
        float bob = moving
                ? (0.5f - 0.5f * (float) Math.cos(phase * 2f)) * pixel * 0.20f
                : 0f;
        float bodyTop = feetY - spriteHeight + bob;
        boolean mirror = direction == FACE_LEFT;

        // Soft contact shadow under Bima.
        paint.setStyle(Paint.Style.FILL);
        paint.setAntiAlias(true);
        paint.setColor(0x660D2418);
        canvas.drawOval(left + pixel * 2.2f, feetY - pixel * 0.85f,
                left + spriteWidth - pixel * 2.2f, feetY + pixel * 0.28f, paint);
        paint.setAntiAlias(false);

        // Pixel outline and color passes.
        for (int row = 0; row < 20; row++) {
            String line = BIMA[row];
            for (int col = 0; col < GRID_W; col++) {
                char symbol = line.charAt(col);
                if (symbol == '.' || hiddenInDirection(direction, row, col)) continue;

                int drawCol = mirror ? GRID_W - 1 - col : col;
                float x = left + drawCol * pixel;
                float y = bodyTop + row * pixel;
                if (isSilhouetteEdge(row, col)) {
                    drawRect(canvas, paint, x - pixel * 0.10f, y - pixel * 0.10f,
                            x + pixel * 1.10f, y + pixel * 1.10f, OUTLINE);
                }
                drawRect(canvas, paint, x, y, x + pixel, y + pixel,
                        pixelColor(symbol, row, col, direction));
            }
        }

        drawFaceAndClothingDetails(canvas, paint, left, bodyTop, pixel, mirror, direction);

        // Exposed forearms and hands move opposite to the legs.
        drawArm(canvas, paint, left + pixel * 1.65f, bodyTop + pixel * 12.5f,
                pixel, -stride * pixel * 1.10f, -stride, false);
        drawArm(canvas, paint, left + pixel * 12.35f, bodyTop + pixel * 12.5f,
                pixel, stride * pixel * 1.10f, stride, true);

        drawLeg(canvas, paint, left, feetY, pixel, mirror ? 9.2f : 5.1f, stride);
        drawLeg(canvas, paint, left, feetY, pixel, mirror ? 5.1f : 9.2f, -stride);

        paint.setAntiAlias(true);
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(Math.max(10f, tileSize * 0.52f));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setShadowLayer(2f, 1f, 1f, 0xCC17251B);
        canvas.drawText(displayName == null || displayName.isEmpty() ? "Bima" : displayName,
                centerX, bodyTop - pixel * 1.7f, paint);
        paint.clearShadowLayer();
        paint.setAntiAlias(false);
    }

    /** Samples eight gait key poses using Catmull-Rom interpolation. */
    private static float sampleEightFrameCurve(float phase) {
        float normalized = phase % TWO_PI;
        if (normalized < 0f) normalized += TWO_PI;
        float position = normalized * WALK_FRAMES / TWO_PI;
        int index = (int) Math.floor(position);
        float t = position - index;
        float p0 = (float) Math.sin((index - 1) * TWO_PI / WALK_FRAMES);
        float p1 = (float) Math.sin(index * TWO_PI / WALK_FRAMES);
        float p2 = (float) Math.sin((index + 1) * TWO_PI / WALK_FRAMES);
        float p3 = (float) Math.sin((index + 2) * TWO_PI / WALK_FRAMES);
        float t2 = t * t;
        float t3 = t2 * t;
        return 0.5f * ((2f * p1) + (-p0 + p2) * t
                + (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2
                + (-p0 + 3f * p1 - 3f * p2 + p3) * t3);
    }

    private static boolean hiddenInDirection(int facing, int row, int col) {
        return (facing == FACE_LEFT || facing == FACE_RIGHT)
                && row == 7 && col >= 4 && col <= 6;
    }

    private static boolean isSilhouetteEdge(int row, int col) {
        return empty(row - 1, col) || empty(row + 1, col)
                || empty(row, col - 1) || empty(row, col + 1);
    }

    private static boolean empty(int row, int col) {
        return row < 0 || row >= 20 || col < 0 || col >= GRID_W
                || BIMA[row].charAt(col) == '.';
    }

    private static int pixelColor(char symbol, int row, int col, int facing) {
        if (facing == FACE_UP && row >= 4 && row <= 10
                && (symbol == 'S' || symbol == 'W' || symbol == 'E'
                || symbol == 'N' || symbol == 'M')) return 0xFF30231F;

        switch (symbol) {
            case 'H': return 0xFF30231F;
            case 'h': return 0xFF77513B;
            case 'S':
                if (col == 3 || col == 12) return 0xFFE5A77D;
                if (row == 8) return 0xFFF6C69A;
                return 0xFFF0B98C;
            case 'W': return 0xFFFFF8E9;
            case 'E': return 0xFF29212A;
            case 'N': return 0xFFB96F5B;
            case 'M': return 0xFF923D50;
            case 'T':
                if (col == 4 || col == 11) return 0xFF2C6594;
                return 0xFF397EB5;
            case 't': return 0xFF79B9E3;
            case 'u': return 0xFF244E7A;
            case 'L': return 0xFF2D6598;
            case 'C': return 0xFFFFE9C5;
            case 'B': return 0xFFFFD46B;
            case 'P':
                if (col == 5 || col == 10) return 0xFF293950;
                return 0xFF34445F;
            case 'p': return 0xFF243149;
            case 'A': return 0xFFE6A77E;
            case 'D': return 0xFF49352C;
            case 'd': return 0xFFC18A58;
            default: return 0;
        }
    }

    private static void drawFaceAndClothingDetails(Canvas canvas, Paint paint,
                                                    float left, float top, float pixel,
                                                    boolean mirror, int facing) {
        if (facing != FACE_UP) {
            float eyeY = top + pixel * 7.15f;
            float eyeLeft = left + pixel * (mirror ? 10.2f : 5.1f);
            float eyeRight = left + pixel * (mirror ? 5.1f : 10.2f);
            drawRect(canvas, paint, eyeLeft, eyeY, eyeLeft + pixel * 0.35f,
                    eyeY + pixel * 0.35f, 0xFFFFFFFF);
            drawRect(canvas, paint, eyeRight, eyeY, eyeRight + pixel * 0.35f,
                    eyeY + pixel * 0.35f, 0xFFFFFFFF);
            drawRect(canvas, paint, left + pixel * 4.1f, top + pixel * 9.1f,
                    left + pixel * 4.8f, top + pixel * 9.7f, 0xFFE8A17E);
            drawRect(canvas, paint, left + pixel * 11.1f, top + pixel * 9.1f,
                    left + pixel * 11.8f, top + pixel * 9.7f, 0xFFE8A17E);
        }

        // Tiny seam, folds, and stitching pixels on the blue shirt.
        drawRect(canvas, paint, left + pixel * 7.75f, top + pixel * 12.1f,
                left + pixel * 8.05f, top + pixel * 15.7f, 0xFF2C6594);
        drawRect(canvas, paint, left + pixel * 6.0f, top + pixel * 13.3f,
                left + pixel * 6.45f, top + pixel * 13.8f, 0xFF9BCBE9);
        drawRect(canvas, paint, left + pixel * 9.4f, top + pixel * 14.5f,
                left + pixel * 9.8f, top + pixel * 15.0f, 0xFF9BCBE9);
        drawRect(canvas, paint, left + pixel * 7.8f, top + pixel * 16.0f,
                left + pixel * 8.2f, top + pixel * 16.5f, 0xFF244E7A);
    }

    private static void drawArm(Canvas canvas, Paint paint, float x, float y,
                                float pixel, float swingY, float swingX,
                                boolean rightSide) {
        float handX = x + swingX * pixel * 0.22f;
        float sleeveY = y + swingY * 0.42f;
        drawBlock(canvas, paint, handX, sleeveY, pixel * 2.0f, pixel * 3.1f,
                0xFF244E7A, 0xFF397EB5);
        drawRect(canvas, paint, handX + pixel * (rightSide ? 1.25f : 0.35f),
                sleeveY + pixel * 0.65f, handX + pixel * (rightSide ? 1.65f : 0.75f),
                sleeveY + pixel * 1.25f, 0xFF79B9E3);

        float forearmY = sleeveY + pixel * 2.7f;
        drawBlock(canvas, paint, handX + pixel * 0.25f, forearmY,
                pixel * 1.55f, pixel * 2.1f, 0xFFD99470, 0xFFF0B98C);
        drawRect(canvas, paint, handX + pixel * 0.45f, forearmY + pixel * 0.45f,
                handX + pixel * 0.75f, forearmY + pixel * 1.55f, 0xFFE6A77E);

        float palmY = forearmY + pixel * 1.75f;
        drawBlock(canvas, paint, handX + pixel * 0.10f, palmY,
                pixel * 1.9f, pixel * 1.55f, 0xFFD99470, 0xFFF0B98C);
        drawRect(canvas, paint, handX + pixel * 0.35f, palmY + pixel * 1.15f,
                handX + pixel * 0.62f, palmY + pixel * 1.55f, 0xFFE6A77E);
        drawRect(canvas, paint, handX + pixel * 1.05f, palmY + pixel * 1.15f,
                handX + pixel * 1.32f, palmY + pixel * 1.55f, 0xFFE6A77E);
    }

    private static void drawLeg(Canvas canvas, Paint paint, float left, float feet,
                                float pixel, float baseColumn, float legStride) {
        float x = left + baseColumn * pixel + legStride * pixel * 0.78f;
        float lift = Math.max(0f, legStride) * pixel * 1.15f;
        float y = feet - GRID_H * pixel - lift;

        drawBlock(canvas, paint, x, y + pixel * 20.0f,
                pixel * 2.35f, pixel * 1.95f, 0xFF243149, 0xFF34445F);
        drawRect(canvas, paint, x + pixel * 1.60f, y + pixel * 20.20f,
                x + pixel * 2.15f, y + pixel * 21.65f, 0xFF202D43);
        drawRect(canvas, paint, x + pixel * 0.45f, y + pixel * 20.55f,
                x + pixel * 0.90f, y + pixel * 20.95f, 0xFF536782);

        drawBlock(canvas, paint, x + pixel * 0.25f, y + pixel * 21.85f,
                pixel * 1.95f, pixel * 0.95f, 0xFFD99470, 0xFFF0B98C);

        drawBlock(canvas, paint, x - pixel * 0.35f, y + pixel * 23.02f,
                pixel * 3.05f, pixel * 0.78f, 0xFF30231F, 0xFF49352C);
        drawRect(canvas, paint, x + pixel * 0.28f, y + pixel * 22.72f,
                x + pixel * 2.15f, y + pixel * 23.22f, 0xFFC18A58);
        drawRect(canvas, paint, x + pixel * 1.48f, y + pixel * 22.72f,
                x + pixel * 1.82f, y + pixel * 23.02f, 0xFFE3B77E);
    }

    private static void drawBlock(Canvas canvas, Paint paint, float x, float y,
                                  float width, float height, int shade, int base) {
        float edge = Math.max(0.35f, Math.min(width, height) * 0.09f);
        drawRect(canvas, paint, x - edge, y - edge,
                x + width + edge, y + height + edge, OUTLINE);
        drawRect(canvas, paint, x, y, x + width, y + height, base);
        drawRect(canvas, paint, x + width * 0.12f, y + height * 0.12f,
                x + width * 0.27f, y + height * 0.88f, shade);
    }

    private static void drawRect(Canvas canvas, Paint paint, float left, float top,
                                 float right, float bottom, int color) {
        paint.setAntiAlias(false);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        int l = Math.round(left);
        int t = Math.round(top);
        canvas.drawRect(l, t, Math.max(l + 1, Math.round(right)),
                Math.max(t + 1, Math.round(bottom)), paint);
    }
}
