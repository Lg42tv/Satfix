package gps.satfix;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** The Open-source licenses and Credits pages, opened from the About screen. */
public class InfoPageActivity extends AppCompatActivity {
    static final String EXTRA_PAGE = "page";
    static final int PAGE_LICENSES = 1;
    static final int PAGE_CREDITS = 2;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_info_page);
        SystemBars.apply(this);

        ImageView back = findViewById(R.id.backButton);
        back.setImageResource(R.drawable.ic_back);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        LinearLayout content = findViewById(R.id.pageContent);
        TextView title = findViewById(R.id.pageTitle);
        if (getIntent().getIntExtra(EXTRA_PAGE, PAGE_LICENSES) == PAGE_CREDITS) {
            title.setText(R.string.about_credits);
            buildCredits(content);
        } else {
            title.setText(R.string.about_licenses);
            buildLicenses(content);
        }
    }

    // ----- Credits: who made what Satfix is built on -----
    private void buildCredits(LinearLayout content) {
        LinearLayout card = newCard(content);
        credit(card, "Satfix", getString(R.string.credit_satfix), AboutUi.REPO_URL);
        credit(card, "gps_locker", getString(R.string.credit_gps_locker),
                "https://github.com/MrRar/gps_locker");
        credit(card, "GPSLogger", getString(R.string.credit_gpslogger),
                "https://github.com/mendhak/gpslogger");
        credit(card, "Material Components for Android", getString(R.string.credit_material),
                "https://github.com/material-components/material-components-android");
    }

    private void credit(LinearLayout card, String name, String description, String url) {
        AboutUi.addRow(this, card, name, description, R.drawable.ic_open_in_new,
                AboutUi.openUrl(this, url));
    }

    // ----- Licenses: tap an entry to read its full text (works offline) -----
    private void buildLicenses(LinearLayout content) {
        license(content, "Satfix", getString(R.string.license_satfix_type),
                getString(R.string.license_satfix_intro, AboutUi.REPO_URL), R.raw.license_gpl2);
        license(content, getString(R.string.license_libs_name),
                getString(R.string.license_apache2_type),
                getString(R.string.license_libs_intro), R.raw.license_apache2);
    }

    private void license(LinearLayout content, String name, String type,
                         final String intro, final int textRes) {
        LinearLayout card = newCard(content);
        final TextView text = (TextView) LayoutInflater.from(this)
                .inflate(R.layout.item_license_text, card, false);
        final View row = AboutUi.addRow(this, card, name, type, R.drawable.ic_chevron_right, null);
        final ImageView arrow = row.findViewById(R.id.rowIcon);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean show = text.getVisibility() != View.VISIBLE;
                if (show && text.length() == 0) {
                    text.setText(intro + "\n\n" + readRaw(textRes));
                }
                text.setVisibility(show ? View.VISIBLE : View.GONE);
                arrow.setRotation(show ? 90 : 0);
            }
        });
        card.addView(text);
    }

    private LinearLayout newCard(LinearLayout content) {
        LinearLayout card = (LinearLayout) LayoutInflater.from(this)
                .inflate(R.layout.item_about_card, content, false);
        content.addView(card);
        return card;
    }

    private String readRaw(int resId) {
        try (InputStream in = getResources().openRawResource(resId);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toString("UTF-8");
        } catch (IOException e) {
            return "";
        }
    }
}
