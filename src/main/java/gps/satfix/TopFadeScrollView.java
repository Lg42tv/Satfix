package gps.satfix;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.ScrollView;

/** A ScrollView that softly fades its content at the top edge, but not at the bottom. */
public class TopFadeScrollView extends ScrollView {
    public TopFadeScrollView(Context context) {
        super(context);
    }

    public TopFadeScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public TopFadeScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected float getBottomFadingEdgeStrength() {
        return 0f;
    }
}
