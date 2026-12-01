package edu.sjsu.cs175.roommate.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.style.UnderlineSpan;
import android.view.LayoutInflater;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.ArrayRes;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;

import edu.sjsu.cs175.roommate.R;
import edu.sjsu.cs175.roommate.databinding.ActivityLeaseInfoBinding;
import edu.sjsu.cs175.roommate.databinding.ItemLeaseSectionBinding;

/**
 * Static guide: lease do's and don'ts, roommate tips and California tenant basics.
 * All text lives in res/values/strings_lease.xml.
 */
public class LeaseInfoActivity extends AppCompatActivity {

    private ActivityLeaseInfoBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLeaseInfoBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setTitle(R.string.title_lease_info);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        addSection(R.string.lease_section_before, R.array.lease_before);
        addSection(R.string.lease_section_donts, R.array.lease_donts);
        addSection(R.string.lease_section_roommates, R.array.lease_roommates);
        addSection(R.string.lease_section_deposit, R.array.lease_deposit);
        addSection(R.string.lease_section_rent, R.array.lease_rent);
        addSection(R.string.lease_section_repairs, R.array.lease_repairs);
        addLinks();
    }

    private ItemLeaseSectionBinding newCard(@StringRes int title) {
        ItemLeaseSectionBinding card = ItemLeaseSectionBinding.inflate(
                LayoutInflater.from(this), binding.sections, false);
        card.sectionTitle.setText(title);
        binding.sections.addView(card.getRoot());
        return card;
    }

    private void addSection(@StringRes int title, @ArrayRes int items) {
        ItemLeaseSectionBinding card = newCard(title);
        for (String item : getResources().getStringArray(items)) {
            card.body.addView(line("•  " + item));
        }
    }

    private void addLinks() {
        ItemLeaseSectionBinding card = newCard(R.string.lease_section_help);
        addLink(card, R.string.lease_link_deposits, R.string.lease_link_deposits_url);
        addLink(card, R.string.lease_link_rentcaps, R.string.lease_link_rentcaps_url);
        addLink(card, R.string.lease_link_tenants, R.string.lease_link_tenants_url);
        addLink(card, R.string.lease_link_sanjose, R.string.lease_link_sanjose_url);
    }

    private void addLink(ItemLeaseSectionBinding card, @StringRes int label, @StringRes int url) {
        SpannableString text = new SpannableString(getString(label));
        text.setSpan(new UnderlineSpan(), 0, text.length(), 0);
        TextView link = line(text);
        link.setTextColor(getColor(R.color.primary));
        link.setOnClickListener(v -> openUrl(getString(url)));
        card.body.addView(link);
    }

    private TextView line(CharSequence text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(15);
        view.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = 6;
        view.setLayoutParams(params);
        return view;
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.lease_no_browser, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
