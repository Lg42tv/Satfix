package gps.satfix;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import com.google.android.material.color.MaterialColors;

/**
 * A round preview of a color palette: the top half is the primary color, the bottom left is the
 * tertiary color and the bottom right is the secondary color. A selected palette gets a ring and
 * a check mark in the middle.
 */
final class PaletteSwatchView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Path check = new Path();
    private final int[] colors;
    private final int ringSelected;
    private final int ringIdle;
    private final int centerFill;
    private final int checkColor;
    private final float density;

    PaletteSwatchView(Context context, int[] colors, boolean selected) {
        super(context);
        this.colors = colors;
        density = context.getResources().getDisplayMetrics().density;
        ringSelected = MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        ringIdle = MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY);
        centerFill = MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorSurface, Color.WHITE);
        checkColor = MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        setSelected(selected);
        setClickable(true);
        setFocusable(true);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        boolean selected = isSelected();
        float stroke = (selected ? 3 : 1) * density;
        float ringRadius = Math.min(cx, cy) - stroke / 2f;
        float gap = 4 * density;
        float radius = ringRadius - stroke / 2f - gap;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(selected ? ringSelected : ringIdle);
        canvas.drawCircle(cx, cy, ringRadius, paint);

        paint.setStyle(Paint.Style.FILL);
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius);
        paint.setColor(colors[0]); // primary: top half
        canvas.drawArc(oval, 180, 180, true, paint);
        paint.setColor(colors[2]); // tertiary: bottom left
        canvas.drawArc(oval, 90, 90, true, paint);
        paint.setColor(colors[1]); // secondary: bottom right
        canvas.drawArc(oval, 0, 90, true, paint);

        if (selected) {
            float badge = radius * 0.5f;
            paint.setColor(centerFill);
            canvas.drawCircle(cx, cy, badge, paint);
            check.reset();
            check.moveTo(cx - badge * 0.45f, cy + badge * 0.02f);
            check.lineTo(cx - badge * 0.1f, cy + badge * 0.38f);
            check.lineTo(cx + badge * 0.5f, cy - badge * 0.35f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * density);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(checkColor);
            canvas.drawPath(check, paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStrokeJoin(Paint.Join.MITER);
        }
    }
}
