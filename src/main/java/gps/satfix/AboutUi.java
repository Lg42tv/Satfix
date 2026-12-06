package gps.satfix;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Small helpers shared by the About, Licenses and Credits screens. */
final class AboutUi {
    static final String REPO_URL = "https://github.com/Lg42tv/Satfix";

    private AboutUi() {}

    /** Adds a tappable row to a card, with a thin line above it when it is not the first. */
    static View addRow(Context context, LinearLayout card, CharSequence title,
                       CharSequence subtitle, int iconRes, View.OnClickListener onClick) {
        LayoutInflater inflater = LayoutInflater.from(context);
        if (card.getChildCount() > 0) {
            inflater.inflate(R.layout.item_stat_divider, card, true);
        }
        View row = inflater.inflate(R.layout.item_about_row, card, false);
        ((TextView) row.findViewById(R.id.rowTitle)).setText(title);
        TextView subtitleView = row.findViewById(R.id.rowSubtitle);
        if (subtitle == null || subtitle.length() == 0) {
            subtitleView.setVisibility(View.GONE);
        } else {
            subtitleView.setText(subtitle);
        }
        ((ImageView) row.findViewById(R.id.rowIcon)).setImageResource(iconRes);
        row.setOnClickListener(onClick);
        card.addView(row);
        return row;
    }

    static View.OnClickListener openUrl(final Context context, final String url) {
        return new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    if (!(context instanceof Activity)) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    }
                    context.startActivity(intent);
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(context, R.string.about_no_browser, Toast.LENGTH_LONG).show();
                }
            }
        };
    }
}
