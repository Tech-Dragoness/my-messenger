package com.example.mymessenger;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private RecyclerView personaRecyclerView;
    private PersonaAdapter personaAdapter;
    private ChatDatabase db;
    private ExecutorService executor = Executors.newSingleThreadExecutor();
    private Button createPersonaButton;
    private ImageButton viewStarredButton;
    private ImageButton profileButton;
    private ImageButton settingsButton;
    private EditText searchEditText;
    private LinearLayout searchContainer;
    private TextView noMatchesText;
    private List<Persona> allPersonas;
    private ActivityResultLauncher<Intent> exportFileLauncher;
    private ActivityResultLauncher<Intent> importFileLauncher;
    private SimpleDateFormat dateFormat = new SimpleDateFormat("MMM d, yyyy", Locale.getDefault());
    private static final String TAG = "MainActivity";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_main);
            Log.d(TAG, "Layout set successfully");

            // Initialize views
            personaRecyclerView = findViewById(R.id.personaRecyclerView);
            createPersonaButton = findViewById(R.id.createPersonaButton);
            searchEditText = findViewById(R.id.searchEditText);
            searchContainer = findViewById(R.id.searchContainer);
            noMatchesText = findViewById(R.id.noMatchesText);
            FrameLayout rootLayout = findViewById(R.id.rootLayout);

            // Configure EditText
            searchEditText.setEnabled(true);
            searchEditText.setFocusable(true);
            searchEditText.setFocusableInTouchMode(true);

            // Handle container clicks
            searchContainer.setOnClickListener(v -> {
                Log.d(TAG, "Search container clicked");
                focusSearchEditText();
            });

            // Handle EditText clicks
            searchEditText.setOnClickListener(v -> {
                Log.d(TAG, "Search EditText clicked");
                focusSearchEditText();
            });

            // Handle clear button clicks
            searchEditText.setOnTouchListener((v, event) -> {
                if (event.getAction() == MotionEvent.ACTION_UP) {
                    if (event.getRawX() >= (searchEditText.getRight() - searchEditText.getCompoundDrawables()[2].getBounds().width())) {
                        searchEditText.setText("");
                        hideKeyboardAndClearFocus();
                        return true;
                    }
                }
                return false;
            });

            // Handle search filtering
            searchEditText.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(Editable s) {
                    filterPersonas(s.toString());
                }
            });

            // Handle clicks outside search bar
            rootLayout.setOnTouchListener((v, event) -> {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    if (searchEditText.hasFocus() && !isPointInsideView(event.getRawX(), event.getRawY(), searchContainer)) {
                        Log.d(TAG, "Clicked outside focused search bar");
                        hideKeyboardAndClearFocus();
                    }
                }
                return false;
            });

            // Initialize database and RecyclerView
            db = ChatDatabase.getDatabase(this);
            personaRecyclerView.setLayoutManager(new LinearLayoutManager(this));
            allPersonas = new ArrayList<>();

            // Initialize activity result launchers
            exportFileLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri uri = result.getData().getData();
                    exportData(uri);
                }
            });

            importFileLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri uri = result.getData().getData();
                    importData(uri);
                }
            });

            // Initialize buttons
            settingsButton = new ImageButton(this);
            settingsButton.setId(View.generateViewId());
            settingsButton.setImageResource(R.drawable.cogwheel);
            settingsButton.setBackground(null);
            settingsButton.setContentDescription("Settings");
            settingsButton.setPadding(12, 12, 12, 12);

            profileButton = new ImageButton(this);
            profileButton.setId(View.generateViewId());
            profileButton.setImageResource(android.R.drawable.ic_menu_gallery);
            profileButton.setBackground(null);
            profileButton.setContentDescription("View Profile");
            profileButton.setPadding(12, 12, 12, 12);

            viewStarredButton = new ImageButton(this);
            viewStarredButton.setId(View.generateViewId());
            viewStarredButton.setImageResource(android.R.drawable.btn_star_big_on);
            viewStarredButton.setBackground(null);
            viewStarredButton.setContentDescription("View Starred Contacts");
            viewStarredButton.setPadding(12, 12, 12, 12);

            // Position buttons
            DisplayMetrics metrics = new DisplayMetrics();
            getWindowManager().getDefaultDisplay().getMetrics(metrics);
            int marginPx = (int) (16 * metrics.density);
            int bottomMarginPx = (int) (32 * metrics.density);
            int buttonSize = (int) (52 * metrics.density);
            int screenWidth = metrics.widthPixels;
            int totalButtonsWidth = buttonSize * 3 + marginPx * 2;
            int startX = (screenWidth - totalButtonsWidth) / 2;

            FrameLayout.LayoutParams settingsParams = new FrameLayout.LayoutParams(buttonSize, buttonSize);
            settingsParams.leftMargin = startX;
            settingsParams.topMargin = metrics.heightPixels - buttonSize - bottomMarginPx;
            settingsButton.setLayoutParams(settingsParams);
            settingsButton.setScaleType(ImageView.ScaleType.FIT_CENTER);

            FrameLayout.LayoutParams profileParams = new FrameLayout.LayoutParams(buttonSize, buttonSize);
            profileParams.leftMargin = startX + buttonSize + marginPx;
            profileParams.topMargin = metrics.heightPixels - buttonSize - bottomMarginPx;
            profileButton.setLayoutParams(profileParams);
            profileButton.setScaleType(ImageView.ScaleType.FIT_CENTER);

            FrameLayout.LayoutParams starParams = new FrameLayout.LayoutParams(buttonSize, buttonSize);
            starParams.leftMargin = startX + buttonSize * 2 + marginPx * 2;
            starParams.topMargin = metrics.heightPixels - buttonSize - bottomMarginPx;
            viewStarredButton.setLayoutParams(starParams);
            viewStarredButton.setScaleType(ImageView.ScaleType.FIT_CENTER);

            rootLayout.addView(settingsButton);
            rootLayout.addView(profileButton);
            rootLayout.addView(viewStarredButton);

            // Calculate the height of the buttons area (button height + bottom margin)
            int buttonHeight = viewStarredButton.getLayoutParams().height; // Button height (52dp)
            int buttonsBottomMargin = metrics.heightPixels - starParams.topMargin - buttonHeight; // Distance from bottom of screen
            int buttonsAreaHeight = buttonHeight + buttonsBottomMargin; // Total height to reserve

            // Set the bottom margin of the RecyclerView
            LinearLayout.LayoutParams recyclerParams = (LinearLayout.LayoutParams) personaRecyclerView.getLayoutParams();
            recyclerParams.bottomMargin = buttonsAreaHeight;
            personaRecyclerView.setLayoutParams(recyclerParams);
            Log.d(TAG, "Set RecyclerView bottom margin to " + buttonsAreaHeight + "px to avoid overlapping buttons");

            // Set button listeners
            viewStarredButton.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, StarredMessagesActivity.class);
                startActivity(intent);
            });

            profileButton.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, ProfileActivity.class);
                startActivity(intent);
            });

            settingsButton.setOnClickListener(v -> {
                PopupMenu popup = new PopupMenu(this, settingsButton);
                popup.getMenu().add(0, 1, 0, "Import Data");
                popup.getMenu().add(0, 2, 0, "Export Data");
                popup.setOnMenuItemClickListener(item -> {
                    switch (item.getItemId()) {
                        case 1:
                            importFile();
                            return true;
                        case 2:
                            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                            intent.addCategory(Intent.CATEGORY_OPENABLE);
                            intent.setType("application/sql");
                            intent.putExtra(Intent.EXTRA_TITLE, "messenger_export.sql");
                            exportFileLauncher.launch(intent);
                            return true;
                        default:
                            return false;
                    }
                });
                popup.show();
            });

            createPersonaButton.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, CreatePersonaActivity.class);
                startActivity(intent);
            });

            // Load personas
            loadPersonas();
            Log.d(TAG, "onCreate completed");
        } catch (Exception e) {
            Log.e(TAG, "Crash in onCreate: " + e.getMessage(), e);
            throw e; // For debugging
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            loadPersonas();
            Log.d(TAG, "onResume completed");
        } catch (Exception e) {
            Log.e(TAG, "Crash in onResume: " + e.getMessage(), e);
        }
    }

    private void loadPersonas() {
        executor.execute(() -> {
            try {
                Profile profile = db.chatDao().getProfile();
                String profileNumber = profile != null && profile.number != null ? profile.number : "";
                Log.d(TAG, "Profile number retrieved: " + profileNumber);
                List<Persona> personas = db.chatDao().getAllPersonas();
                Log.d(TAG, "Total personas retrieved: " + personas.size());
                for (Persona p : personas) {
                    Log.d(TAG, "Persona: id=" + p.id + ", name=" + p.name + ", number=" + p.number + ", contactId=" + p.contactId);
                }
                List<Persona> contactPersonas = new ArrayList<>();
                List<Integer> seenContactIds = new ArrayList<>();
                Map<Integer, List<Persona>> personasByContactId = new HashMap<>();

                // Group personas by contactId
                for (Persona p : personas) {
                    if (p.contactId > 0) {
                        personasByContactId.computeIfAbsent(p.contactId, k -> new ArrayList<>()).add(p);
                    }
                }

                // Select contact persona for each contactId
                for (Map.Entry<Integer, List<Persona>> entry : personasByContactId.entrySet()) {
                    int contactId = entry.getKey();
                    List<Persona> pair = entry.getValue();
                    Log.d(TAG, "Processing contactId=" + contactId + ", persona count=" + pair.size());
                    if (pair.isEmpty()) {
                        Log.w(TAG, "No personas for contactId=" + contactId);
                        continue;
                    }
                    Persona contactPersona = null;
                    // Prefer persona that doesn't match profile number
                    for (Persona p : pair) {
                        if (p.number != null && !p.number.equals(profileNumber)) {
                            contactPersona = p;
                            break;
                        }
                    }
                    // Fallback: if no distinct number, prefer persona with different name or first non-profile persona
                    if (contactPersona == null) {
                        for (Persona p : pair) {
                            if (p.number != null && p.number.equals(profileNumber) && p.name != null && !p.name.equals(profile.name)) {
                                contactPersona = p;
                                break;
                            }
                        }
                    }
                    if (contactPersona == null && !pair.isEmpty()) {
                        contactPersona = pair.get(0);
                        Log.w(TAG, "No distinct persona for contactId=" + contactId + ", using first persona id=" + contactPersona.id);
                    }
                    if (contactPersona != null && !seenContactIds.contains(contactId)) {
                        contactPersonas.add(contactPersona);
                        seenContactIds.add(contactId);
                        Log.d(TAG, "Selected contact persona: id=" + contactPersona.id + ", name=" + contactPersona.name + ", number=" + contactPersona.number + ", contactId=" + contactId);
                    } else {
                        Log.w(TAG, "No valid contact persona for contactId=" + contactId);
                    }
                }

                Log.d(TAG, "Loaded personas: total=" + personas.size() + ", contacts=" + contactPersonas.size());
                runOnUiThread(() -> {
                    try {
                        allPersonas.clear();
                        allPersonas.addAll(contactPersonas);
                        if (personaAdapter == null) {
                            personaAdapter = new PersonaAdapter(contactPersonas, personaId -> {
                                executor.execute(() -> {
                                    Persona persona = db.chatDao().getPersonaById(personaId);
                                    if (persona != null) {
                                        Log.d(TAG, "Opening chat for persona: id=" + persona.id + ", name=" + persona.name + ", contactId=" + persona.contactId);
                                        Intent intent = new Intent(MainActivity.this, ChatActivity.class);
                                        intent.putExtra("CONTACT_ID", persona.contactId);
                                        intent.putExtra("INITIAL_PERSONA", "contact");
                                        runOnUiThread(() -> startActivity(intent));
                                    } else {
                                        Log.e(TAG, "Persona not found for id=" + personaId);
                                    }
                                });
                            }, this::showDeleteConfirmationDialog);
                            personaRecyclerView.setAdapter(personaAdapter);
                        } else {
                            personaAdapter.updateList(contactPersonas);
                        }
                        filterPersonas(searchEditText.getText().toString());
                    } catch (Exception e) {
                        Log.e(TAG, "Failed to update UI: " + e.getMessage(), e);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Failed to load personas: " + e.getMessage(), e);
            }
        });
    }

    private void focusSearchEditText() {
        try {
            searchEditText.setEnabled(true);
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    searchEditText.requestFocus();
                    InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) {
                        imm.showSoftInput(searchEditText, InputMethodManager.SHOW_IMPLICIT);
                        Log.d(TAG, "Requested focus and keyboard");
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Failed to focus search: " + e.getMessage(), e);
                }
            }, 100);
        } catch (Exception e) {
            Log.e(TAG, "Failed to focus search: " + e.getMessage(), e);
        }
    }

    private void hideKeyboardAndClearFocus() {
        try {
            searchEditText.clearFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(searchEditText.getWindowToken(), 0);
                Log.d(TAG, "Hid keyboard and cleared focus");
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to hide keyboard: " + e.getMessage(), e);
        }
    }

    private boolean isPointInsideView(float x, float y, View view) {
        try {
            int[] location = new int[2];
            view.getLocationOnScreen(location);
            int viewX = location[0];
            int viewY = location[1];
            return (x >= viewX && x <= (viewX + view.getWidth()) &&
                    y >= viewY && y <= (viewY + view.getHeight()));
        } catch (Exception e) {
            Log.e(TAG, "Failed to check view bounds: " + e.getMessage(), e);
            return false;
        }
    }

    private void filterPersonas(String query) {
        try {
            List<Persona> filteredList = new ArrayList<>();
            boolean hasMatches = false;
            boolean isSearching = query != null && !query.trim().isEmpty();
            if (!isSearching) {
                filteredList.addAll(allPersonas);
                hasMatches = !allPersonas.isEmpty();
            } else {
                String lowerQuery = query.toLowerCase(Locale.getDefault());
                for (Persona p : allPersonas) {
                    String name = p.name != null ? p.name : "";
                    if (name.toLowerCase(Locale.getDefault()).contains(lowerQuery)) {
                        filteredList.add(p);
                        hasMatches = true;
                    }
                }
            }
            personaAdapter.updateList(filteredList);
            noMatchesText.setVisibility(isSearching && !hasMatches ? View.VISIBLE : View.GONE);
        } catch (Exception e) {
            Log.e(TAG, "Failed to filter personas: " + e.getMessage(), e);
        }
    }

    private void exportData(Uri uri) {
        executor.execute(() -> {
            try {
                List<Persona> personas = db.chatDao().getAllPersonas();
                List<ChatMessage> messages = db.chatDao().getAllMessages();
                List<CallRecord> callRecords = db.chatDao().getAllCallRecords();
                Profile profile = db.chatDao().getProfile();
                StringBuilder sql = new StringBuilder();
                sql.append("-- Messenger Data Export\n");
                sql.append("-- Profile\n");
                if (profile != null) {
                    sql.append(String.format("INSERT INTO profile (id, name, number, profilePicUri) VALUES (%d, '%s', '%s', %s);\n",
                            profile.id, escapeSql(profile.name), escapeSql(profile.number),
                            profile.profilePicUri == null ? "NULL" : "'" + escapeSql(profile.profilePicUri) + "'"));
                }
                sql.append("\n-- Personas\n");
                for (Persona p : personas) {
                    sql.append(String.format("INSERT INTO personas (id, name, number, profilePicUri, contactId) VALUES (%d, '%s', '%s', %s, %d);\n",
                            p.id, escapeSql(p.name), escapeSql(p.number),
                            p.profilePicUri == null ? "NULL" : "'" + escapeSql(p.profilePicUri) + "'", p.contactId));
                }
                sql.append("\n-- Messages\n");
                String lastDate = null;
                for (ChatMessage m : messages) {
                    String messageDate = dateFormat.format(m.getTimestamp());
                    if (!messageDate.equals(lastDate)) {
                        sql.append(String.format("-- Date: %s\n", messageDate));
                        lastDate = messageDate;
                    }
                    sql.append(String.format("INSERT INTO chat_messages (id, personaId, message, sender, timestamp, isStarred) " +
                                    "VALUES (%d, %d, '%s', '%s', %d, %d);\n",
                            m.id, m.personaId, escapeSql(m.getText()), escapeSql(m.getSender()), m.getTimestamp(), m.isStarred ? 1 : 0));
                }
                sql.append("\n-- Call Records\n");
                lastDate = null;
                for (CallRecord c : callRecords) {
                    String callDate = dateFormat.format(c.startTime);
                    if (!callDate.equals(lastDate)) {
                        sql.append(String.format("-- Date: %s\n", callDate));
                        lastDate = callDate;
                    }
                    sql.append(String.format("INSERT INTO call_records (id, personaId, startTime, duration, ringDuration, status) " +
                                    "VALUES (%d, %d, %d, %d, %d, '%s');\n",
                            c.id, c.personaId, c.startTime, c.duration, c.ringDuration, escapeSql(c.status)));
                }

                String encodedData = Base64.getEncoder().encodeToString(sql.toString().getBytes());

                try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                    os.write(encodedData.getBytes());
                }
                runOnUiThread(() -> new AlertDialog.Builder(this)
                        .setTitle("Export Successful")
                        .setMessage("Data exported successfully.")
                        .setPositiveButton("OK", null)
                        .show());
            } catch (Exception e) {
                Log.e(TAG, "Export failed: " + e.getMessage(), e);
                runOnUiThread(() -> new AlertDialog.Builder(this)
                        .setTitle("Export Failed")
                        .setMessage("Error: " + e.getMessage())
                        .setPositiveButton("OK", null)
                        .show());
            }
        });
    }

    private void importFile() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/sql");
            importFileLauncher.launch(intent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to launch import: " + e.getMessage(), e);
        }
    }

    private void importData(Uri uri) {
        executor.execute(() -> {
            List<String> errors = new ArrayList<>();
            boolean importSuccessful = false;
            try {
                try (InputStream is = getContentResolver().openInputStream(uri)) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(is));
                    StringBuilder encodedData = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        encodedData.append(line);
                    }

                    byte[] decodedBytes = Base64.getDecoder().decode(encodedData.toString());
                    String sqlContent = new String(decodedBytes);

                    // Split into SQL statements
                    List<String> sqlStatements = new ArrayList<>();
                    String[] lines = sqlContent.split("\n");
                    StringBuilder statement = new StringBuilder();
                    for (String sqlLine : lines) {
                        if (sqlLine.trim().startsWith("--")) continue;
                        statement.append(sqlLine);
                        if (sqlLine.endsWith(";")) {
                            sqlStatements.add(statement.toString());
                            statement = new StringBuilder();
                        }
                    }

                    // Clear existing data (except profile, which is replaced)
                    db.chatDao().deleteAllPersonas();
                    db.chatDao().deleteAllMessages();
                    db.chatDao().deleteAllCallRecords();
                    Log.d(TAG, "Cleared existing personas, messages, and call records");

                    // Collect personas by contactId
                    Map<Integer, List<Persona>> personasByContactId = new HashMap<>();
                    Profile profileToImport = null;
                    List<ChatMessage> messagesToImport = new ArrayList<>();
                    List<CallRecord> callRecordsToImport = new ArrayList<>();
                    Map<Integer, Integer> idMapping = new HashMap<>(); // oldId -> newId

                    // Parse SQL statements
                    for (String sql : sqlStatements) {
                        sql = sql.trim();
                        try {
                            if (sql.startsWith("INSERT INTO profile")) {
                                String[] values = parseSqlValues(sql, 4);
                                int id = Integer.parseInt(values[0].trim());
                                String name = unescapeSql(values[1]);
                                String number = unescapeSql(values[2]);
                                String profilePicUri = values[3].trim().equals("NULL") ? null : unescapeSql(values[3]);
                                profileToImport = new Profile(name, number, profilePicUri);
                                profileToImport.id = id;
                                Log.d(TAG, "Parsed profile: id=" + id + ", name=" + name);
                            } else if (sql.startsWith("INSERT INTO personas")) {
                                String[] values = parseSqlValues(sql, 5);
                                int id = Integer.parseInt(values[0].trim());
                                String name = unescapeSql(values[1]);
                                String number = unescapeSql(values[2]);
                                String profilePicUri = values[3].trim().equals("NULL") ? null : unescapeSql(values[3]);
                                int contactId = Integer.parseInt(values[4].trim());
                                Persona persona = new Persona(name, number, profilePicUri, contactId);
                                persona.id = id; // Temporary, will be reassigned
                                personasByContactId.computeIfAbsent(contactId, k -> new ArrayList<>()).add(persona);
                                Log.d(TAG, "Parsed persona: id=" + id + ", name=" + name + ", contactId=" + contactId);
                            } else if (sql.startsWith("INSERT INTO chat_messages")) {
                                String[] values = parseSqlValues(sql, 6);
                                int id = Integer.parseInt(values[0].trim());
                                int personaId = Integer.parseInt(values[1].trim());
                                String message = unescapeSql(values[2]);
                                String sender = unescapeSql(values[3]);
                                long timestamp = Long.parseLong(values[4].trim());
                                boolean isStarred = values[5].trim().equals("1");
                                ChatMessage msg = new ChatMessage(personaId, sender, message, timestamp, isStarred);
                                msg.id = id;
                                messagesToImport.add(msg);
                                Log.d(TAG, "Parsed message: id=" + id + ", personaId=" + personaId);
                            } else if (sql.startsWith("INSERT INTO call_records")) {
                                String[] values = parseSqlValues(sql, 6);
                                int id = Integer.parseInt(values[0].trim());
                                int personaId = Integer.parseInt(values[1].trim());
                                long startTime = Long.parseLong(values[2].trim());
                                long duration = Long.parseLong(values[3].trim());
                                long ringDuration = Long.parseLong(values[4].trim());
                                String status = unescapeSql(values[5]);
                                CallRecord callRecord = new CallRecord(personaId, startTime, duration, ringDuration, status);
                                callRecord.id = id;
                                callRecordsToImport.add(callRecord);
                                Log.d(TAG, "Parsed call record: id=" + id + ", personaId=" + personaId);
                            }
                        } catch (Exception e) {
                            errors.add("Failed to parse SQL: " + sql + "\nError: " + e.getMessage());
                            Log.e(TAG, "Parse error: " + e.getMessage(), e);
                        }
                    }

                    // Import profile
                    if (profileToImport != null) {
                        db.chatDao().insertProfile(profileToImport);
                        Log.d(TAG, "Imported profile: id=" + profileToImport.id);
                    } else {
                        errors.add("No profile found in import file");
                    }

                    // Import personas with stricter duplicate checks
                    List<Persona> existingPersonas = new ArrayList<>();
                    for (Map.Entry<Integer, List<Persona>> entry : personasByContactId.entrySet()) {
                        int contactId = entry.getKey();
                        List<Persona> pair = entry.getValue();
                        if (pair.size() != 2) {
                            errors.add("Invalid persona pair for contactId=" + contactId + ": expected 2 personas, found " + pair.size());
                            continue;
                        }

                        // Identify contact and user personas
                        Persona contactPersona = null;
                        Persona userPersona = null;
                        String profileNumber = profileToImport != null ? profileToImport.number : "";
                        for (Persona p : pair) {
                            if (p.number != null && p.number.equals(profileNumber)) {
                                userPersona = p;
                            } else {
                                contactPersona = p;
                            }
                        }

                        if (contactPersona == null || userPersona == null) {
                            errors.add("Invalid persona pair for contactId=" + contactId + ": missing contact or user persona");
                            continue;
                        }

                        // Check for duplicates by name and number
                        boolean isDuplicate = false;
                        for (Persona existing : existingPersonas) {
                            if ((contactPersona.name != null && contactPersona.name.trim().equals(existing.name != null ? existing.name.trim() : "") &&
                                    contactPersona.number != null && contactPersona.number.trim().equals(existing.number != null ? existing.number.trim() : "")) ||
                                    (userPersona.name != null && userPersona.name.trim().equals(existing.name != null ? existing.name.trim() : "") &&
                                            userPersona.number != null && userPersona.number.trim().equals(existing.number != null ? existing.number.trim() : ""))) {
                                isDuplicate = true;
                                break;
                            }
                        }

                        if (!isDuplicate) {
                            // Insert contact persona
                            int oldContactId = contactPersona.id;
                            contactPersona.id = 0; // Let Room auto-generate new ID
                            db.chatDao().insertPersona(contactPersona);
                            Persona insertedContact = db.chatDao().getPersonaByNumberAndContactId(contactPersona.number, contactId);
                            if (insertedContact != null) {
                                idMapping.put(oldContactId, insertedContact.id);
                                existingPersonas.add(insertedContact);
                                Log.d(TAG, "Imported contact persona: oldId=" + oldContactId + ", newId=" + insertedContact.id + ", contactId=" + contactId);
                            } else {
                                errors.add("Failed to insert contact persona: name=" + contactPersona.name + ", number=" + contactPersona.number);
                            }

                            // Insert user persona
                            int oldUserId = userPersona.id;
                            userPersona.id = 0; // Let Room auto-generate new ID
                            db.chatDao().insertPersona(userPersona);
                            Persona insertedUser = db.chatDao().getPersonaByNumberAndContactId(userPersona.number, contactId);
                            if (insertedUser != null) {
                                idMapping.put(oldUserId, insertedUser.id);
                                existingPersonas.add(insertedUser);
                                Log.d(TAG, "Imported user persona: oldId=" + oldUserId + ", newId=" + insertedUser.id + ", contactId=" + contactId);
                            } else {
                                errors.add("Failed to insert user persona: name=" + userPersona.name + ", number=" + userPersona.number);
                            }
                        } else {
                            Log.d(TAG, "Skipped duplicate persona pair: contactId=" + contactId);
                        }
                    }

                    // Import messages
                    for (ChatMessage msg : messagesToImport) {
                        if (idMapping.containsKey(msg.personaId)) {
                            msg.personaId = idMapping.get(msg.personaId);
                            msg.id = 0; // New ID
                            db.chatDao().insertMessage(msg);
                            Log.d(TAG, "Imported message: newPersonaId=" + msg.personaId);
                        } else {
                            errors.add("Skipped message: personaId=" + msg.personaId + " not found");
                        }
                    }

                    // Import call records
                    for (CallRecord record : callRecordsToImport) {
                        if (idMapping.containsKey(record.personaId)) {
                            record.personaId = idMapping.get(record.personaId);
                            record.id = 0; // New ID
                            db.chatDao().insertCallRecord(record);
                            Log.d(TAG, "Imported call record: newPersonaId=" + record.personaId);
                        } else {
                            errors.add("Skipped call record: personaId=" + record.personaId + " not found");
                        }
                    }

                    importSuccessful = errors.isEmpty() && !personasByContactId.isEmpty();
                }
            } catch (Exception e) {
                errors.add("Import failed: " + e.getMessage());
                Log.e(TAG, "Import failed: " + e.getMessage(), e);
            }

            final boolean isImportSuccessful = importSuccessful;
            // Show result
            runOnUiThread(() -> {
                try {
                    if (isImportSuccessful) {
                        loadPersonas(); // Refresh UI properly
                        new AlertDialog.Builder(this)
                                .setTitle("Import Successful")
                                .setMessage("Data imported successfully.")
                                .setPositiveButton("OK", null)
                                .show();
                    } else {
                        String errorMsg = "Import failed with " + errors.size() + " errors:\n" + String.join("\n", errors);
                        new AlertDialog.Builder(this)
                                .setTitle("Import Failed")
                                .setMessage(errorMsg)
                                .setPositiveButton("OK", null)
                                .show();
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Failed to update UI after import: " + e.getMessage(), e);
                }
            });
        });
    }

    private String[] parseSqlValues(String sql, int expectedCount) {
        String valuesPart = sql.substring(sql.indexOf("VALUES (") + 8, sql.lastIndexOf(");"));
        List<String> values = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (char c : valuesPart.toCharArray()) {
            if (c == '\'') {
                inQuotes = !inQuotes;
                current.append(c);
            } else if (c == ',' && !inQuotes) {
                values.add(current.toString().trim());
                current = new StringBuilder();
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) {
            values.add(current.toString().trim());
        }
        if (values.size() != expectedCount) {
            throw new IllegalArgumentException("Expected " + expectedCount + " values, found " + values.size());
        }
        return values.toArray(new String[0]);
    }

    private String escapeSql(String input) {
        if (input == null) return "";
        return input.replace("'", "''");
    }

    private String unescapeSql(String input) {
        if (input == null || input.length() < 2) return input;
        input = input.trim();
        if (input.startsWith("'") && input.endsWith("'")) {
            input = input.substring(1, input.length() - 1);
        }
        return input.replace("''", "'");
    }

    private void showDeleteConfirmationDialog(int personaId) {
        try {
            new AlertDialog.Builder(this)
                    .setTitle("Delete Contact")
                    .setMessage("Are you sure you want to delete this contact? This will remove all messages and call records.")
                    .setPositiveButton("Delete", (dialog, which) -> deletePersona(personaId))
                    .setNegativeButton("Cancel", null)
                    .show();
        } catch (Exception e) {
            Log.e(TAG, "Failed to show delete dialog: " + e.getMessage(), e);
        }
    }

    private void deletePersona(int personaId) {
        executor.execute(() -> {
            try {
                // Fetch contactId for the persona
                Persona persona = db.chatDao().getPersonaById(personaId);
                if (persona == null) {
                    Log.e(TAG, "Persona not found: id=" + personaId);
                    return;
                }
                int contactId = persona.contactId;
                // Log personas before deletion
                List<Persona> personas = db.chatDao().getAllPersonasByContactId(contactId);
                Log.d(TAG, "Deleting contact: personaId=" + personaId + ", contactId=" + contactId + ", personasToDelete=" + personas.size());
                for (Persona p : personas) {
                    Log.d(TAG, " To delete: id=" + p.id + ", name=" + p.name + ", contactId=" + p.contactId);
                }

                // Delete all personas, messages, and call records
                db.chatDao().deletePersonasByContactId(contactId);
                db.chatDao().deleteMessagesByContactId(contactId);
                db.chatDao().deleteCallRecordsByContactId(contactId);

                // Refresh personas using loadPersonas to ensure correct contact persona filtering
                Log.d(TAG, "Contact deleted: contactId=" + contactId + ", triggering full refresh");
                runOnUiThread(() -> {
                    try {
                        loadPersonas(); // Replaced manual update with loadPersonas to apply contact persona filtering
                        Log.d(TAG, "UI refresh triggered after deletion");
                    } catch (Exception e) {
                        Log.e(TAG, "Failed to refresh UI after deletion: " + e.getMessage(), e);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Failed to delete contact: " + e.getMessage(), e);
            }
        });
    }

    @Override
    protected void onDestroy() {
        try {
            super.onDestroy();
            executor.shutdown();
            Log.d(TAG, "Executor shutdown successfully");
        } catch (Exception e) {
            Log.e(TAG, "Failed to shutdown executor: " + e.getMessage(), e);
        }
    }
}