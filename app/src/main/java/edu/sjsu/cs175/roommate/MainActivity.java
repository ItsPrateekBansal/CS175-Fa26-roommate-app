package edu.sjsu.cs175.roommate;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.firebase.auth.FirebaseAuth;

import edu.sjsu.cs175.roommate.auth.LoginActivity;
import edu.sjsu.cs175.roommate.auth.ProfileActivity;
import edu.sjsu.cs175.roommate.chores.ChoreReminders;
import edu.sjsu.cs175.roommate.databinding.ActivityMainBinding;
import edu.sjsu.cs175.roommate.expenses.ExpensesFragment;
import edu.sjsu.cs175.roommate.ui.ChatFragment;
import edu.sjsu.cs175.roommate.ui.ChoresFragment;
import edu.sjsu.cs175.roommate.ui.GroceryFragment;
import edu.sjsu.cs175.roommate.ui.LeaseInfoActivity;
import edu.sjsu.cs175.roommate.ui.MatchesFragment;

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
                    getIntent().getBooleanExtra(EXTRA_OPEN_CHORES, false) ? R.id.nav_chores : R.id.nav_matches);
        }

        ChoreReminders.schedule(this);
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
        }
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

    private void showScreen(int itemId) {
        Fragment fragment;
        int title;
        if (itemId == R.id.nav_chat) {
            fragment = new ChatFragment();
            title = R.string.title_chat;
        } else if (itemId == R.id.nav_expenses) {
            fragment = new ExpensesFragment();
            title = R.string.title_expenses;
        } else if (itemId == R.id.nav_chores) {
            fragment = new ChoresFragment();
            title = R.string.title_chores;
        } else if (itemId == R.id.nav_grocery) {
            fragment = new GroceryFragment();
            title = R.string.title_grocery;
        } else {
            fragment = new MatchesFragment();
            title = R.string.title_matches;
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit();
        setTitle(title);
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
        } else if (id == R.id.action_lease_info) {
            startActivity(new Intent(this, LeaseInfoActivity.class));
            return true;
        } else if (id == R.id.action_logout) {
            ChoreReminders.cancel(this);
            FirebaseAuth.getInstance().signOut();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
