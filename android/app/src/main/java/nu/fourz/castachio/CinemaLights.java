package nu.fourz.castachio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.database.ContentObserver;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

/** Draws only the animated foreground of the waiting screen in the original artwork coordinates. */
public final class CinemaLights extends View {
    private static final long FRAME_DELAY_MS = 64;
    private static final int[] CABIN_LIGHTS = {1002, 1051, 1067, 1078, 1085, 1237, 1244, 1252};
    private static final int[] FIREFLY_X = {986, 1094, 1398, 1508, 1595, 1756, 1832};
    private static final int[] FIREFLY_Y = {607, 589, 551, 578, 548, 596, 556};

    private final Matrix artwork = new Matrix();
    private final Paint paint = new Paint();
    private final Path beam = new Path();
    private final LinearGradient beamLight = new LinearGradient(
            1250, 534, 1450, 534, new int[]{0xffedeade, 0x70bacfcc, 0x00bacfcc},
            new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
    private final RadialGradient lens = new RadialGradient(
            1247, 534, 38, 0xfffff3de, 0x00fff3de, Shader.TileMode.CLAMP);
    private final RadialGradient halo = new RadialGradient(
            0, 0, 15, 0xfff5ef54, 0x00c5e74e, Shader.TileMode.CLAMP);
    private final Runnable frame = this::invalidate;
    private final ContentObserver motionSettings = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override public void onChange(boolean selfChange) {
            if (!isShown()) return;
            removeCallbacks(frame);
            postDelayed(frame, FRAME_DELAY_MS);
        }
    };

    public CinemaLights(Context context, AttributeSet attributes) {
        super(context, attributes);
        beam.moveTo(1242, 526);
        beam.lineTo(1456, 333);
        beam.lineTo(1456, 483);
        beam.lineTo(1250, 546);
        beam.close();
    }

    void align(Matrix crop) {
        RectF bounds = new RectF(890, 315, 1890, 665);
        crop.mapRect(bounds);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) getLayoutParams();
        params.leftMargin = (int) Math.floor(bounds.left);
        params.topMargin = (int) Math.floor(bounds.top);
        params.width = (int) Math.ceil(bounds.right) - params.leftMargin;
        params.height = (int) Math.ceil(bounds.bottom) - params.topMargin;
        artwork.set(crop);
        artwork.postTranslate(-params.leftMargin, -params.topMargin);
        setLayoutParams(params);
    }

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        getContext().getContentResolver().registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, motionSettings);
    }

    @Override public void onDetachedFromWindow() {
        getContext().getContentResolver().unregisterContentObserver(motionSettings);
        removeCallbacks(frame);
        super.onDetachedFromWindow();
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        removeCallbacks(frame);
        if (visible) invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        removeCallbacks(frame);
        if (!isShown() || getWindowVisibility() != VISIBLE || !ValueAnimator.areAnimatorsEnabled()) return;
        double time = SystemClock.uptimeMillis() / 1000.0;
        canvas.save();
        canvas.concat(artwork);
        reflections(canvas, time);
        projector(canvas, time);
        fireflies(canvas, time);
        canvas.restore();
        postDelayed(frame, FRAME_DELAY_MS);
    }

    private void reflections(Canvas canvas, double time) {
        paint.setColor(0xffffbd72);
        for (int x : CABIN_LIGHTS) {
            shimmer(canvas, x, 461, 6, 5, 115, time);
        }
        paint.setColor(0xffecc0de);
        shimmer(canvas, 1000, 520, 8, 95, 78, time);
    }

    private void shimmer(Canvas canvas, int x, int y, int rows, int spread, int alpha, double time) {
        for (int row = 0; row < rows; row++) {
            double phase = row * 2.4 + x;
            float drift = (float) Math.sin(time * 0.79 + phase);
            float light = wave(time * 2.5 - row * 0.88 + x);
            float left = Math.round(x + spread * (0.73 * Math.sin(phase) + 0.2 * drift));
            float top = y + row * 5;
            float width = Math.round(2 + spread * (0.05 + light * 0.30));
            paint.setAlpha(Math.round(alpha * light * light));
            canvas.drawRect(left, top, left + width, top + 2, paint);
        }
    }

    private void projector(Canvas canvas, double time) {
        float pulse = wave(time * 1.28) * 0.8f + wave(time * 3.6) * 0.2f;
        paint.setShader(beamLight);
        paint.setAlpha(10 + Math.round(31 * pulse));
        canvas.drawPath(beam, paint);
        paint.setShader(lens);
        paint.setAlpha(64 + Math.round(102 * pulse));
        canvas.drawCircle(1247, 534, 38, paint);
        paint.setShader(null);
    }

    private void fireflies(Canvas canvas, double time) {
        for (int i = 0; i < FIREFLY_X.length; i++) {
            double phase = time * (0.55 + i * 0.024) + i * 2.4;
            float glow = wave(phase * 2.36);
            if (glow < 0.25f) continue;
            canvas.save();
            canvas.translate(Math.round(FIREFLY_X[i] + Math.sin(phase) * 24),
                    Math.round(FIREFLY_Y[i] + Math.cos(phase * 1.6) * 11));
            paint.setShader(halo);
            paint.setAlpha(Math.round(100 * glow * glow));
            canvas.drawCircle(0, 0, 15, paint);
            paint.setShader(null);
            paint.setColor(0xfffffba0);
            paint.setAlpha(Math.round(255 * glow * glow));
            canvas.drawRect(-2, -2, 2, 2, paint);
            canvas.restore();
        }
    }

    private static float wave(double phase) {
        return (float) (0.5 + 0.5 * Math.sin(phase));
    }
}
