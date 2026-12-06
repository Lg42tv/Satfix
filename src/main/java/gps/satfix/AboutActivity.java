package gps.satfix;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/** About screen: icon, version, source code, licenses and credits. */
public class AboutActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);
        SystemBars.apply(this);

        ImageView back = findViewById(R.id.backButton);
        back.setImageResource(R.drawable.ic_back);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        ((TextView) findViewById(R.id.aboutVersion))
                .setText(getString(R.string.about_version, versionName()));

        LinearLayout card = findViewById(R.id.aboutCard);
        AboutUi.addRow(this, card, getString(R.string.about_source),
                AboutUi.REPO_URL.replace("https://", ""), R.drawable.ic_open_in_new,
                AboutUi.openUrl(this, AboutUi.REPO_URL));
        AboutUi.addRow(this, card, getString(R.string.about_report), null,
                R.drawable.ic_open_in_new,
                AboutUi.openUrl(this, AboutUi.REPO_URL + "/issues"));
        AboutUi.addRow(this, card, getString(R.string.about_licenses), null,
                R.drawable.ic_chevron_right, openPage(InfoPageActivity.PAGE_LICENSES));
        AboutUi.addRow(this, card, getString(R.string.about_credits), null,
                R.drawable.ic_chevron_right, openPage(InfoPageActivity.PAGE_CREDITS));
    }

    private View.OnClickListener openPage(final int page) {
        return new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(AboutActivity.this, InfoPageActivity.class);
                intent.putExtra(InfoPageActivity.EXTRA_PAGE, page);
                startActivity(intent);
            }
        };
    }

    private String versionName() {
        try {
            String name = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return name == null ? "" : name;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }
}
