package edu.sjsu.cs175.roommate.ui;

import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import edu.sjsu.cs175.roommate.R;
import edu.sjsu.cs175.roommate.databinding.ActivityLeaseInfoBinding;

/** Static page: lease do's and don'ts and basic tenant rights. */
public class LeaseInfoActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityLeaseInfoBinding binding = ActivityLeaseInfoBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setTitle(R.string.title_lease_info);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        LinearLayout root = binding.sections;
        addSection(root, R.string.lease_dos_title, R.array.lease_dos);
        addSection(root, R.string.lease_donts_title, R.array.lease_donts);
        addSection(root, R.string.lease_rights_title, R.array.lease_rights);
        addSection(root, R.string.lease_roommates_title, R.array.lease_roommates);

        TextView note = new TextView(this);
        note.setText(R.string.lease_disclaimer);
        note.setTextSize(13);
        note.setPadding(0, dp(24), 0, dp(8));
        note.setTypeface(note.getTypeface(), Typeface.ITALIC);
        root.addView(note);
    }

    private void addSection(LinearLayout root, int titleRes, int itemsRes) {
        TextView title = new TextView(this);
        title.setText(titleRes);
        title.setTextSize(18);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        title.setPadding(0, root.getChildCount() == 0 ? 0 : dp(20), 0, dp(6));
        root.addView(title);
        for (String item : getResources().getStringArray(itemsRes)) {
            TextView line = new TextView(this);
            line.setText(getString(R.string.lease_bullet, item));
            line.setTextSize(15);
            line.setPadding(dp(4), dp(4), 0, dp(4));
            root.addView(line);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
