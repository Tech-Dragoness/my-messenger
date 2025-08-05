package com.example.mymessenger;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import androidx.appcompat.widget.SearchView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.graphics.BitmapFactory;
import android.os.Build;

public class ChatActivity extends AppCompatActivity implements ChatAdapter.MessageUpdateListener {
    private static final int CALL_ACTIVITY_REQUEST_CODE = 100;
    private static final int PERSONA_PROFILE_REQUEST_CODE = 101;
    private static final String TAG = "ChatActivity";

    private ChatDatabase db;
    private ChatAdapter chatAdapter;
    private RecyclerView recyclerView;
    private EditText messageInput;
    private String currentPersona = "contact";
    private boolean isUserProfilePersona = true;
    private int contactPersonaId = -1;
    private int userPersonaId = -1;
    private int contactId = -1;
    private int currentPersonaId = -1;
    private ImageView personaProfilePic;
    private TextView personaName, personaNumber;
    private TextView noMatchesText;
    private ImageButton searchButton, callButton, backButton;
    private SearchView searchView;
    private Persona persona;
    private Profile profile;
    private boolean hasScrolledOnStart = false;
    private boolean hasScrolledForKeyboard = false;
    private boolean hasTargetMessage = false;
    private int messageId = -1;
    private ExecutorService executor = Executors.newSingleThreadExecutor();
    private SimpleDateFormat dateFormat = new SimpleDateFormat("MMM d, yyyy", Locale.getDefault());
    private List<Object> allItems = new ArrayList<>();
    private String currentQuery = "";
    private int lastVisiblePosition = -1;
    private boolean shouldScrollToBottom = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);
        Log.d(TAG, "onCreate started");

        db = ChatDatabase.getDatabase(this);
        contactId = getIntent().getIntExtra("CONTACT_ID", -1);
        String initialPersona = getIntent().getStringExtra("INITIAL_PERSONA");
        messageId = getIntent().getIntExtra("MESSAGE_ID", -1);
        hasTargetMessage = messageId != -1;
        shouldScrollToBottom = false; // Always false on initial load; set to true only when needed (e.g., sending a message)

        if ("contact".equals(initialPersona)) {
            currentPersona = "contact";
            isUserProfilePersona = true;
        } else {
            currentPersona = "user";
            isUserProfilePersona = false;
        }
        Log.d(TAG, "contactId=" + contactId + ", initialPersona=" + initialPersona + ", messageId=" + messageId);

        if (contactId == -1) {
            Log.e(TAG, "Invalid contact ID: " + contactId);
            finish();
            return;
        }

        executor.execute(() -> {
            try {
                List<Persona> personas = db.chatDao().getPersonasByContactId(contactId);
                Profile profile = db.chatDao().getProfile();
                String profileNumber = profile != null && profile.number != null ? profile.number : "";
                String profileName = profile != null && profile.name != null ? profile.name : "Me";
                String profilePicUri = profile != null ? profile.profilePicUri : null;
                Log.d(TAG, "Profile number=" + profileNumber + ", name=" + profileName + ", picUri=" + profilePicUri + ", personas count=" + personas.size());

                if (personas.isEmpty()) {
                    Log.w(TAG, "No personas for contactId=" + contactId + ", creating default");
                    Persona defaultPersona = new Persona("Unknown Contact", "unknown", null, contactId);
                    db.chatDao().insertPersona(defaultPersona);
                    personas = db.chatDao().getPersonasByContactId(contactId);
                    Log.d(TAG, "Created default persona, new personas count=" + personas.size());
                }

                int contactIdLocal = -1, userId = -1;
                for (Persona p : personas) {
                    Log.d(TAG, "Persona: id=" + p.id + ", name=" + p.name + ", number=" + p.number + ", contactId=" + p.contactId);
                    if (p.number != null && p.number.equals(profileNumber)) {
                        userId = p.id;
                        if (p.name == null || p.name.isEmpty()) {
                            p.name = profileName;
                            db.chatDao().updatePersona(p);
                            Log.d(TAG, "Initialized user persona id=" + p.id + " name to " + profileName);
                        }
                        // Remove profilePicUri sync to respect null values
                    } else if (contactIdLocal == -1) {
                        contactIdLocal = p.id;
                    }
                }
                if (userId == -1) {
                    // Create user persona if none exists
                    Persona userPersona = new Persona(profileName, profileNumber, profilePicUri, contactId);
                    db.chatDao().insertPersona(userPersona);
                    personas = db.chatDao().getPersonasByContactId(contactId);
                    for (Persona p : personas) {
                        if (p.number != null && p.number.equals(profileNumber)) {
                            userId = p.id;
                            Log.d(TAG, "Created user persona id=" + p.id + ", name=" + profileName);
                            break;
                        }
                    }
                }
                if (contactIdLocal == -1 && !personas.isEmpty()) {
                    contactIdLocal = personas.get(0).id;
                    Log.d(TAG, "Fallback: selected first persona as contact, id=" + contactIdLocal);
                }

                final int finalContactId = contactIdLocal;
                final int finalUserId = userId;
                runOnUiThread(() -> {
                    contactPersonaId = finalContactId;
                    userPersonaId = finalUserId;
                    currentPersonaId = isUserProfilePersona ? contactPersonaId : userPersonaId;
                    Log.d(TAG, "Assigned: contactPersonaId=" + contactPersonaId + ", userPersonaId=" + userPersonaId + ", currentPersonaId=" + currentPersonaId);

                    if (contactPersonaId == -1) {
                        Log.e(TAG, "Invalid persona IDs: contact=" + contactPersonaId + ", user=" + userPersonaId);
                        finish();
                    } else {
                        initializeActivity();
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Failed to load personas: " + e.getMessage(), e);
                runOnUiThread(() -> finish());
            }
        });
    }

    private void initializeActivity() {
        Log.d(TAG, "Initializing activity");
        recyclerView = findViewById(R.id.recyclerView);
        messageInput = findViewById(R.id.messageInput);
        Button sendButton = findViewById(R.id.sendButton);
        Button switchButton = findViewById(R.id.switchButton);
        backButton = findViewById(R.id.backButton);
        searchButton = findViewById(R.id.searchButton);
        callButton = findViewById(R.id.callButton);
        searchView = findViewById(R.id.searchView);
        personaProfilePic = findViewById(R.id.personaProfilePic);
        personaName = findViewById(R.id.personaName);
        personaNumber = findViewById(R.id.personaNumber);
        noMatchesText = findViewById(R.id.noMatchesText);

        chatAdapter = new ChatAdapter(new ArrayList<>(), currentPersona, db.chatDao(), this, this, userPersonaId, contactPersonaId);
        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        recyclerView.setLayoutManager(layoutManager);
        recyclerView.setAdapter(chatAdapter);
        Log.d(TAG, "RecyclerView adapter set");

        if (hasTargetMessage) {
            messageInput.clearFocus();
        }

        recyclerView.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (hasTargetMessage && messageId != -1 && !hasScrolledOnStart) {
                attemptScrollToMessage(messageId, allItems, 0);
            }
        });

        findViewById(R.id.clickableHeader).setOnClickListener(v -> {
            Log.d(TAG, "Header clicked, launching PersonaProfileActivity with personaId=" + currentPersonaId);
            Intent intent = new Intent(ChatActivity.this, PersonaProfileActivity.class);
            intent.putExtra("PERSONA_ID", currentPersonaId);
            intent.putExtra("IS_USER_PROFILE_PERSONA", isUserProfilePersona);
            startActivityForResult(intent, PERSONA_PROFILE_REQUEST_CODE);
        });

        sendButton.setOnClickListener(v -> {
            String text = messageInput.getText().toString().trim();
            if (!text.isEmpty()) {
                Log.d(TAG, "Sending message: " + text);
                sendMessage(text);
                messageInput.setText("");
            }
        });

        switchButton.setOnClickListener(v -> {
            Log.d(TAG, "Switching persona from " + currentPersona);
            switchPersona();
        });

        backButton.setOnClickListener(v -> {
            Log.d(TAG, "Back button pressed");
            finish();
        });

        callButton.setOnClickListener(v -> {
            Log.d(TAG, "Call button pressed");
            executor.execute(() -> {
                Persona localPersona = db.chatDao().getPersonaById(currentPersonaId);
                List<Persona> contactPersonas = db.chatDao().getPersonasByContactId(contactId);
                Persona otherPersona = null;
                for (Persona p : contactPersonas) {
                    if (p.id != currentPersonaId) {
                        otherPersona = p;
                        break;
                    }
                }
                int initiatorId = localPersona != null ? localPersona.id : -1;
                int otherId = otherPersona != null ? otherPersona.id : -1;
                Log.d(TAG, "Call: initiatorId=" + initiatorId + ", otherId=" + otherId);
                runOnUiThread(() -> {
                    Intent intent = new Intent(ChatActivity.this, CallActivity.class);
                    intent.putExtra("INITIATOR_ID", initiatorId);
                    intent.putExtra("OTHER_ID", otherId);
                    intent.putExtra("IS_CALLER", true);
                    startActivityForResult(intent, CALL_ACTIVITY_REQUEST_CODE);
                });
            });
        });

        searchButton.setOnClickListener(v -> {
            Log.d(TAG, "Search button pressed");
            searchView.setVisibility(View.VISIBLE);
            searchButton.setVisibility(View.GONE);
            searchView.setIconified(false);
            searchView.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                EditText searchEditText = searchView.findViewById(androidx.appcompat.R.id.search_src_text);
                if (searchEditText != null) {
                    searchEditText.setTextColor(getResources().getColor(android.R.color.white));
                    searchEditText.setHintTextColor(getResources().getColor(android.R.color.white));
                    Drawable[] drawables = searchEditText.getCompoundDrawables();
                    if (drawables[0] != null) {
                        drawables[0].setColorFilter(Color.parseColor("#F5F5F5"), PorterDuff.Mode.SRC_IN);
                        Log.d(TAG, "Tinted search icon drawable");
                    }
                    imm.showSoftInput(searchEditText, InputMethodManager.SHOW_IMPLICIT);
                }
            }
            ImageView closeIcon = searchView.findViewById(androidx.appcompat.R.id.search_close_btn);
            if (closeIcon != null) {
                closeIcon.setColorFilter(Color.parseColor("#FFFFFF"), PorterDuff.Mode.SRC_IN);
                Log.d(TAG, "Tinted close icon");
            }
        });

        searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                Log.d(TAG, "Search query submitted: " + query);
                filterMessages(query);
                return true;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                Log.d(TAG, "Search query changed: " + newText);
                filterMessages(newText);
                return true;
            }
        });

        searchView.setOnCloseListener(() -> {
            Log.d(TAG, "Search view closed");
            searchView.setVisibility(View.GONE);
            searchButton.setVisibility(View.VISIBLE);
            filterMessages("");
            searchView.setQuery("", false);
            noMatchesText.setVisibility(View.GONE);
            return false;
        });

        loadMessages(messageId);
        loadPersonaDetails();
        recyclerView.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            int heightDiff = recyclerView.getRootView().getHeight() - recyclerView.getHeight();
            if (heightDiff > 200) {
                if (!hasScrolledForKeyboard && chatAdapter.getItemCount() > 0) {
                    // Only scroll to bottom if messageInput has focus (i.e., user is typing)
                    if (messageInput.hasFocus()) {
                        recyclerView.post(() -> recyclerView.smoothScrollToPosition(chatAdapter.getItemCount() - 1));
                        hasScrolledForKeyboard = true;
                        Log.d(TAG, "Scrolled to bottom due to keyboard");
                    }
                }
            } else {
                hasScrolledForKeyboard = false;
            }
        });
        Log.d(TAG, "Activity initialized");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        Log.d(TAG, "onActivityResult: requestCode=" + requestCode + ", resultCode=" + resultCode);
        if (requestCode == PERSONA_PROFILE_REQUEST_CODE && resultCode == RESULT_OK && data != null) {
            int returnedPersonaId = data.getIntExtra("PERSONA_ID", -1);
            boolean isPersonaResult = data.getBooleanExtra("IS_USER_PROFILE_PERSONA", false);
            String name = data.getStringExtra("name");
            String number = data.getStringExtra("number");
            String picUri = data.getStringExtra("PERSONA_PIC_URI");
            Log.d(TAG, "Updating persona: id=" + returnedPersonaId + ", name=" + name + ", number=" + number + ", isPersonaResult=" + isPersonaResult);
            executor.execute(() -> {
                if (isPersonaResult && returnedPersonaId != -1) {
                    // Contact persona update
                    Persona updatedPersona = db.chatDao().getPersonaById(returnedPersonaId);
                    if (updatedPersona != null) {
                        updatedPersona.name = name != null ? name : updatedPersona.name;
                        updatedPersona.number = number != null ? number : updatedPersona.number;
                        updatedPersona.profilePicUri = picUri != null ? picUri : updatedPersona.profilePicUri;
                        db.chatDao().updatePersona(updatedPersona);
                        Log.d(TAG, "Contact persona updated: id=" + returnedPersonaId + ", name=" + name);
                    }
                } else {
                    // User profile update
                    Profile updatedProfile = db.chatDao().getProfile();
                    if (updatedProfile != null) {
                        updatedProfile.name = name != null ? name : updatedProfile.name;
                        updatedProfile.number = number != null ? number : updatedProfile.number;
                        updatedProfile.profilePicUri = picUri != null ? picUri : updatedProfile.profilePicUri;
                        db.chatDao().updateProfile(updatedProfile.name, updatedProfile.number, updatedProfile.profilePicUri);
                        profile = updatedProfile;
                        Log.d(TAG, "User profile updated: name=" + updatedProfile.name);
                    }
                }
                // Always refresh persona for currentPersonaId
                persona = db.chatDao().getPersonaById(currentPersonaId);
                runOnUiThread(() -> updateHeader());
            });
        } else if (requestCode == CALL_ACTIVITY_REQUEST_CODE && resultCode == RESULT_OK && data != null) {
            boolean callEnded = data.getBooleanExtra("CALL_ENDED", false);
            if (callEnded) {
                Log.d(TAG, "Call ended, reloading messages");
                loadMessages(-1);
            }
        }
    }

    @Override
    public void onMessagesUpdated() {
        Log.d(TAG, "Messages updated, reloading");
        loadMessages(-1);
    }

    private void loadMessages(int targetMessageId) {
        LinearLayoutManager layoutManager = (LinearLayoutManager) recyclerView.getLayoutManager();
        lastVisiblePosition = layoutManager.findFirstVisibleItemPosition();
        Log.d(TAG, "Preserving scroll position: lastVisiblePosition=" + lastVisiblePosition);
        executor.execute(() -> {
            Log.d(TAG, "Loading messages for contactId=" + contactId);
            List<Persona> personas = db.chatDao().getPersonasByContactId(contactId);
            List<Integer> personaIds = new ArrayList<>();
            for (Persona p : personas) {
                personaIds.add(p.id);
            }
            List<ChatMessage> messages = db.chatDao().getMessagesForPersonaIds(personaIds);
            List<CallRecord> callRecords = db.chatDao().getCallRecordsForPersonaIds(personaIds);
            List<Object> items = new ArrayList<>();
            String lastDate = null;

            int msgIndex = 0;
            int callIndex = 0;
            while (msgIndex < messages.size() || callIndex < callRecords.size()) {
                long timestamp;
                Object item;
                if (msgIndex < messages.size() && (callIndex >= callRecords.size() ||
                        messages.get(msgIndex).getTimestamp() <= callRecords.get(callIndex).startTime)) {
                    item = messages.get(msgIndex);
                    timestamp = messages.get(msgIndex).getTimestamp();
                    msgIndex++;
                } else {
                    item = callRecords.get(callIndex);
                    timestamp = callRecords.get(callIndex).startTime;
                    callIndex++;
                }
                String messageDate = dateFormat.format(new Date(timestamp));
                if (!messageDate.equals(lastDate)) {
                    items.add(messageDate);
                    lastDate = messageDate;
                }
                items.add(item);
            }
            Log.d(TAG, "Loaded " + messages.size() + " messages, " + callRecords.size() + " call records");

            runOnUiThread(() -> {
                allItems.clear();
                allItems.addAll(items);
                filterMessages(currentQuery);
                // hasScrolledOnStart will be set in filterMessages or attemptScrollToMessage
            });
        });
    }

    private void attemptScrollToMessage(int targetMessageId, List<Object> items, int attemptCount) {
        final int MAX_ATTEMPTS = 3;
        final long RETRY_DELAY_MS = 200;

        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof ChatMessage && ((ChatMessage) items.get(i)).id == targetMessageId) {
                int adapterPosition = i;
                recyclerView.smoothScrollToPosition(adapterPosition);
                hasScrolledOnStart = true;
                hasTargetMessage = false;
                Log.d(TAG, "Scrolled to target message at position " + adapterPosition);
                return;
            }
        }

        if (attemptCount < MAX_ATTEMPTS) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                attemptScrollToMessage(targetMessageId, allItems, attemptCount + 1);
                Log.d(TAG, "Retrying scroll to message ID " + targetMessageId + ", attempt " + (attemptCount + 1));
            }, RETRY_DELAY_MS);
        } else {
            Log.w(TAG, "Failed to scroll to message ID " + targetMessageId + " after " + MAX_ATTEMPTS + " attempts");
        }
    }

    private void filterMessages(String query) {
        Log.d(TAG, "Filtering messages with query: " + query);
        currentQuery = query;
        List<Object> filteredItems = new ArrayList<>();
        boolean hasMessages = false;
        if (query == null || query.trim().isEmpty()) {
            filteredItems.addAll(allItems);
            hasMessages = allItems.stream().anyMatch(item -> item instanceof ChatMessage);
        } else {
            String lowerQuery = query.toLowerCase(Locale.getDefault());
            String lastDate = null;
            for (Object item : allItems) {
                if (item instanceof String) {
                    lastDate = (String) item;
                } else if (item instanceof ChatMessage) {
                    ChatMessage message = (ChatMessage) item;
                    if (message.getText() != null && message.getText().toLowerCase(Locale.getDefault()).contains(lowerQuery)) {
                        if (lastDate != null) {
                            filteredItems.add(lastDate);
                            lastDate = null;
                        }
                        filteredItems.add(message);
                        hasMessages = true;
                    }
                } else if (item instanceof CallRecord) {
                    filteredItems.add(item);
                }
            }
        }
        chatAdapter.updateMessagesWithHeaders(filteredItems, currentPersona, query);
        // Scroll to bottom if a new message was sent
        if (shouldScrollToBottom && filteredItems.size() > 0) {
            recyclerView.post(() -> recyclerView.smoothScrollToPosition(chatAdapter.getItemCount() - 1));
            shouldScrollToBottom = false;
            Log.d(TAG, "Scrolled to bottom after sending message");
        }
        // Scroll to bottom on initial load if no target message
        if (!hasTargetMessage && !hasScrolledOnStart && filteredItems.size() > 0) {
            recyclerView.post(() -> recyclerView.smoothScrollToPosition(chatAdapter.getItemCount() - 1));
            hasScrolledOnStart = true;
            Log.d(TAG, "Scrolled to bottom on initial load");
        }
        noMatchesText.setVisibility(hasMessages ? View.GONE : !query.trim().isEmpty() ? View.VISIBLE : View.GONE);
        Log.d(TAG, "Filtered items: " + filteredItems.size() + ", hasMessages=" + hasMessages);
    }

    private void sendMessage(String text) {
        executor.execute(() -> {
            Log.d(TAG, "Inserting message: personaId=" + currentPersonaId + ", sender=" + currentPersona + ", text='" + text + "'");
            ChatMessage message = new ChatMessage(currentPersonaId, currentPersona, text, System.currentTimeMillis(), false);
            db.chatDao().insertMessage(message);
            shouldScrollToBottom = true;
            loadMessages(-1);
        });
    }

    private void switchPersona() {
        currentPersona = currentPersona.equals("user") ? "contact" : "user";
        isUserProfilePersona = currentPersona.equals("contact");
        currentPersonaId = isUserProfilePersona ? contactPersonaId : userPersonaId;
        Log.d(TAG, "Switched to persona: " + currentPersona + ", personaId=" + currentPersonaId);
        runOnUiThread(() -> {
            chatAdapter.setCurrentPersona(currentPersona);
            chatAdapter.updateMessagesWithHeaders(allItems, currentPersona, currentQuery);
            loadPersonaDetails();
            shouldScrollToBottom = false;
        });
    }

    private void loadPersonaDetails() {
        executor.execute(() -> {
            Log.d(TAG, "Loading persona details for personaId=" + currentPersonaId);
            persona = db.chatDao().getPersonaById(currentPersonaId);
            profile = db.chatDao().getProfile();
            runOnUiThread(() -> updateHeader());
        });
    }

    private void updateHeader() {
        String displayName = persona != null && persona.name != null && !persona.name.isEmpty() ? persona.name : "You";
        String displayNumber = persona != null && persona.number != null ? persona.number : "";
        String displayPicUri = persona != null ? persona.profilePicUri : null;
        Log.d(TAG, "Updating header: name=" + displayName + ", number=" + displayNumber + ", picUri=" + displayPicUri + ", isUserProfilePersona=" + isUserProfilePersona);

        personaName.setText(displayName);
        personaNumber.setText(displayNumber);
        if (displayPicUri != null) {
            try {
                Bitmap bitmap;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    bitmap = BitmapFactory.decodeStream(getContentResolver().openInputStream(Uri.parse(displayPicUri)));
                } else {
                    bitmap = MediaStore.Images.Media.getBitmap(getContentResolver(), Uri.parse(displayPicUri));
                }
                personaProfilePic.setImageBitmap(bitmap);
            } catch (Exception e) {
                Log.e(TAG, "Failed to load profile pic: " + e.getMessage(), e);
                personaProfilePic.setImageResource(android.R.drawable.ic_menu_gallery);
            }
        } else {
            personaProfilePic.setImageResource(android.R.drawable.ic_menu_gallery);
        }
        Log.d(TAG, "Header updated: name=" + displayName + ", number=" + displayNumber + ", picUri=" + displayPicUri + ", id=" + currentPersonaId);
    }

    @Override
    protected void onDestroy() {
        try {
            super.onDestroy();
            executor.shutdown();
            Log.d(TAG, "Activity completed");
        } catch (Exception e) {
            Log.e(TAG, "Failed to shutdown executor: " + e.getMessage(), e);
        }
    }
}