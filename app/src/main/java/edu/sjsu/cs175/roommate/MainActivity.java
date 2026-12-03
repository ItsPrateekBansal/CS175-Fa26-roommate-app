package edu.sjsu.cs175.roommate;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.os.LocaleListCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;

import edu.sjsu.cs175.roommate.auth.LoginActivity;
import edu.sjsu.cs175.roommate.auth.ProfileActivity;
import edu.sjsu.cs175.roommate.chat.ChatNotifier;
import edu.sjsu.cs175.roommate.chores.ChoreReminders;
import edu.sjsu.cs175.roommate.databinding.ActivityMainBinding;
import edu.sjsu.cs175.roommate.expenses.ExpensesFragment;
import edu.sjsu.cs175.roommate.ui.ChatFragment;
import edu.sjsu.cs175.roommate.ui.ChoresFragment;
import edu.sjsu.cs175.roommate.ui.GroceryFragment;
import edu.sjsu.cs175.roommate.ui.LeaseInfoActivity;
import edu.sjsu.cs175.roommate.ui.HouseholdFragment;

public class MainActivity extends AppCompatActivity {

    /** Set by chore reminder notifications to open the Chores tab. */
    public static final String EXTRA_OPEN_CHORES = "open_chores";
    private static final int REQUEST_NOTIFICATIONS = 1001;

    private ActivityMainBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setSupportActionBar(binding.toolbar);

        binding.bottomNav.setOnItemSelectedListener(item -> {
            showScreen(item.getItemId());
            return true;
        });

        if (savedInstanceState == null) {
            binding.bottomNav.setSelectedItemId(
                    getIntent().getBooleanExtra(EXTRA_OPEN_CHORES, false) ? R.id.nav_chores : R.id.nav_household);
        }

        ChoreReminders.schedule(this);
        ChatNotifier.schedule(this);
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (binding != null) ChatNotifier.onScreenStarted(this);
    }

    @Override
    protected void onStop() {
        if (binding != null) ChatNotifier.onScreenStopped();
        super.onStop();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Tapping a chore reminder while the app is already open.
        if (binding != null && intent.getBooleanExtra(EXTRA_OPEN_CHORES, false)) {
            binding.bottomNav.setSelectedItemId(R.id.nav_chores);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        // Permission just granted: check again so this week's reminders show now.
        if (requestCode == REQUEST_NOTIFICATIONS && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            ChoreReminders.schedule(this);
        }
    }

    @Override
    protected void onPostCreate(@Nullable Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        // After rotation the selected tab is restored but the title isn't; set it again.
        if (binding != null && savedInstanceState != null) {
            setTitle(titleFor(binding.bottomNav.getSelectedItemId()));
        }
    }

    private void showScreen(int itemId) {
        Fragment fragment;
        if (itemId == R.id.nav_chat) {
            fragment = new ChatFragment();
        } else if (itemId == R.id.nav_expenses) {
            fragment = new ExpensesFragment();
        } else if (itemId == R.id.nav_chores) {
            fragment = new ChoresFragment();
        } else if (itemId == R.id.nav_grocery) {
            fragment = new GroceryFragment();
        } else {
            fragment = new HouseholdFragment();
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit();
        setTitle(titleFor(itemId));
    }

    private static int titleFor(int itemId) {
        if (itemId == R.id.nav_chat) return R.string.title_chat;
        if (itemId == R.id.nav_expenses) return R.string.title_expenses;
        if (itemId == R.id.nav_chores) return R.string.title_chores;
        if (itemId == R.id.nav_grocery) return R.string.title_grocery;
        return R.string.title_household;
    }

    /**
     * Lets the user pick the app's language. "System default" follows the phone.
     * AppCompat saves the choice and recreates the screen in the new language.
     */
    private void chooseLanguage() {
        String[] tags = {"", "en", "es"};
        String[] labels = {getString(R.string.language_system),
                getString(R.string.language_english), getString(R.string.language_spanish)};
        String current = AppCompatDelegate.getApplicationLocales().toLanguageTags();
        int checked = 0;
        for (int i = 1; i < tags.length; i++) {
            if (current.startsWith(tags[i])) checked = i;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_language)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    AppCompatDelegate.setApplicationLocales(
                            LocaleListCompat.forLanguageTags(tags[which]));
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.top_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_profile) {
            startActivity(new Intent(this, ProfileActivity.class));
            return true;
        } else if (id == R.id.action_language) {
            chooseLanguage();
            return true;
        } else if (id == R.id.action_lease_info) {
            startActivity(new Intent(this, LeaseInfoActivity.class));
            return true;
        } else if (id == R.id.action_logout) {
            ChoreReminders.cancel(this);
            ChatNotifier.cancel(this);
            FirebaseAuth.getInstance().signOut();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
