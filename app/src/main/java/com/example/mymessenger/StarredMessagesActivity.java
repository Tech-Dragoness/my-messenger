package com.example.mymessenger;

import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class StarredMessagesActivity extends AppCompatActivity implements ChatAdapter.MessageUpdateListener {
    private RecyclerView starredRecyclerView;
    private ChatAdapter chatAdapter;
    private ChatDatabase db;
    private TextView noStarredMessagesText;
    private ImageButton backButton;
    private ExecutorService executor = Executors.newSingleThreadExecutor();
    private SimpleDateFormat dateFormat = new SimpleDateFormat("MMM d, yyyy", Locale.getDefault());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_starred_messages);

        db = ChatDatabase.getDatabase(this);
        starredRecyclerView = findViewById(R.id.recyclerView_starred_messages);
        noStarredMessagesText = findViewById(R.id.tv_no_starred_messages);
        backButton = findViewById(R.id.backButton);
        starredRecyclerView.setLayoutManager(new LinearLayoutManager(this));

        // Back button
        backButton.setOnClickListener(v -> finish());

        // Initialize adapter with "starred" persona
        chatAdapter = new ChatAdapter(new ArrayList<>(), "starred", db.chatDao(), this, this, this::onMessageClicked);
        starredRecyclerView.setAdapter(chatAdapter);

        loadStarredMessages();
    }

    private void loadStarredMessages() {
        executor.execute(() -> {
            List<ChatMessage> starredMessages = db.chatDao().getStarredMessages();
            List<Object> items = new ArrayList<>();
            int lastContactId = -1;
            String lastDate = null;
            Profile profile = db.chatDao().getProfile();
            String profileNumber = profile != null ? profile.number : null;

            for (ChatMessage message : starredMessages) {
                Persona persona = db.chatDao().getPersonaById(message.personaId);
                int contactId = persona != null ? persona.contactId : -1;
                String messageDate = dateFormat.format(new Date(message.getTimestamp()));

                // Set sender based on profile number
                String messagePersona = (persona != null && persona.number != null && profileNumber != null && persona.number.equals(profileNumber)) ? "user" : "contact";
                message.setSender(messagePersona);
                Log.d("StarredMessages", "Message id=" + message.id + ", personaId=" + message.personaId + ", sender=" + messagePersona + ", contactId=" + contactId);

                if (!messageDate.equals(lastDate)) {
                    items.add(messageDate);
                    lastDate = messageDate;
                }
                if (contactId != lastContactId && contactId != -1) {
                    List<Persona> contactPersonas = db.chatDao().getPersonasByContactId(contactId);
                    String contactName = "Unknown Contact";
                    if (!contactPersonas.isEmpty()) {
                        for (Persona p : contactPersonas) {
                            if (profileNumber == null || !p.number.equals(profileNumber)) {
                                contactName = p.name != null ? p.name : "Unknown Contact";
                                break;
                            }
                        }
                        if (contactName.equals("Unknown Contact")) {
                            contactName = contactPersonas.get(0).name != null ? contactPersonas.get(0).name : "Contact";
                        }
                    }
                    items.add(contactName);
                    lastContactId = contactId;
                }
                items.add(message);
            }

            runOnUiThread(() -> {
                chatAdapter.updateMessagesWithHeaders(items, "starred", "");
                noStarredMessagesText.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            });
        });
    }

    @Override
    public void onMessagesUpdated() {
        loadStarredMessages();
    }

    private void onMessageClicked(ChatMessage message) {
        executor.execute(() -> {
            Persona persona = db.chatDao().getPersonaById(message.personaId);
            int contactId = persona != null ? persona.contactId : -1;
            runOnUiThread(() -> {
                Intent intent = new Intent(this, ChatActivity.class);
                intent.putExtra("CONTACT_ID", contactId);
                intent.putExtra("MESSAGE_ID", message.id);
                intent.putExtra("INITIAL_PERSONA", "contact");
                startActivity(intent);
            });
        });
    }
}