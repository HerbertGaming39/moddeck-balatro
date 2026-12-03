package dev.moddeck.balatro;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * The table behind everything: Balatro's slowly turning pinwheel of felt swooshes.
 *
 * The swirl is painted once into a bitmap (only when the theme changes), then each frame is
 * a single rotated texture draw, so the animation costs almost nothing on a phone.
 */
final class Background extends View {

    private static final int SIDE = 1024;
    private static final long TURN_MS = 72000L;

    private static int top = 0xFF0B2C24;
    private static int bottom = 0xFF04100C;
    private static int swirlA = 0xFF17584A;
    private static int swirlB = 0xFF0A2B23;

    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint texture = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint vignette = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();

    private Bitmap swirl;
    private Shader vignetteShader;
    private int vignetteWidth;
    private int vignetteHeight;
    private boolean animate = true;
    private long started;

    Background(Context context) {
        super(context);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        started = System.currentTimeMillis();
    }

    static void use(Theme.Palette palette) {
        top = palette.color(Theme.BACKGROUND_TOP);
        bottom = palette.color(Theme.BACKGROUND_BOTTOM);
        swirlA = palette.color(Theme.SWIRL_A);
        swirlB = palette.color(Theme.SWIRL_B);
        cached = null;
    }

    private static Bitmap cached;

    void setAnimated(boolean animated) {
        animate = animated;
        invalidate();
    }

    private Bitmap swirlBitmap() {
        if (cached == null) cached = paint(swirlA, swirlB);
        return cached;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        if (width == 0 || height == 0) return;

        if (base.getShader() == null) {
            base.setShader(new LinearGradient(0, 0, width * 0.35f, height,
                top, bottom, Shader.TileMode.CLAMP));
        }
        canvas.drawRect(0, 0, width, height, base);

        Bitmap bitmap = swirlBitmap();
        float scale = (float) Math.hypot(width, height) * 1.02f / SIDE;
        matrix.reset();
        matrix.postTranslate(-SIDE / 2f, -SIDE / 2f);
        matrix.postScale(scale, scale);
        matrix.postRotate(angle());
        matrix.postTranslate(width / 2f, height / 2f);
        canvas.drawBitmap(bitmap, matrix, texture);

        if (vignetteShader == null || vignetteWidth != width || vignetteHeight != height) {
            float radius = (float) Math.hypot(width, height) * 0.62f;
            vignetteShader = new RadialGradient(width / 2f, height / 2f, radius,
                new int[]{withAlpha(bottom, 0), withAlpha(bottom, 40), withAlpha(bottom, 190)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
            vignette.setShader(vignetteShader);
            vignetteWidth = width;
            vignetteHeight = height;
        }
        canvas.drawRect(0, 0, width, height, vignette);

        if (animate && isShown()) postInvalidateOnAnimation();
    }

    private float angle() {
        if (!animate) return 0f;
        long elapsed = (System.currentTimeMillis() - started) % TURN_MS;
        return elapsed * 360f / TURN_MS;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (started == 0) started = System.currentTimeMillis();
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        animate = false;
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) invalidate();
    }

    /** Bakes the pinwheel: rings of soft curved bands, alternating the two swirl tones. */
    private static Bitmap paint(int first, int second) {
        Bitmap bitmap = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        float centre = SIDE / 2f;

        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setShader(new RadialGradient(centre, centre, SIDE * 0.52f,
            new int[]{withAlpha(first, 132), withAlpha(second, 22)},
            new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(centre, centre, SIDE * 0.52f, glow);

        Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
        band.setStyle(Paint.Style.STROKE);
        band.setStrokeCap(Paint.Cap.ROUND);
        int[] tones = {first, second};

        for (int ring = 0; ring < 8; ring++) {
            float radius = SIDE * (0.13f + ring * 0.058f);
            band.setStrokeWidth(SIDE * (0.082f - ring * 0.0062f));
            band.setColor(withAlpha(tones[ring % 2], 150 - ring * 11));
            RectF oval = new RectF(centre - radius, centre - radius, centre + radius, centre + radius);
            int blades = 3 + ring;
            float step = 360f / blades;
            for (int blade = 0; blade < blades; blade++) {
                canvas.drawArc(oval, blade * step + ring * 13f, step * 0.66f, false, band);
            }
        }
        return bitmap;
    }

    private static int withAlpha(int color, int alpha) {
        int safe = alpha < 0 ? 0 : (alpha > 255 ? 255 : alpha);
        return (color & 0x00FFFFFF) | (safe << 24);
    }
}
