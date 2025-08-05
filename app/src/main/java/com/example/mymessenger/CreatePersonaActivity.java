package com.example.mymessenger;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.FileProvider;
import com.yalantis.ucrop.UCrop;
import de.hdodenhof.circleimageview.CircleImageView;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CreatePersonaActivity extends AppCompatActivity {
    private static final String TAG = "CreatePersonaActivity";

    private EditText nameInput, numberInput;
    private Button savePersonaButton;
    private CircleImageView profilePic;
    private ImageButton editPicButton;
    private ChatDatabase db;
    private ExecutorService executor = Executors.newSingleThreadExecutor();
    private String profilePicUri;
    private ActivityResultLauncher<Intent> imagePickerLauncher;
    private ActivityResultLauncher<Intent> uCropLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_create_persona);

        // Initialize views
        nameInput = findViewById(R.id.nameInput);
        numberInput = findViewById(R.id.numberInput);
        savePersonaButton = findViewById(R.id.savePersonaButton);
        profilePic = findViewById(R.id.profilePic);
        editPicButton = findViewById(R.id.editPicButton);
        db = ChatDatabase.getDatabase(this);

        // Set up toolbar
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayShowTitleEnabled(false);
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setHomeAsUpIndicator(android.R.drawable.ic_menu_close_clear_cancel);
        }

        // Initialize image picker
        imagePickerLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                Uri sourceUri = result.getData().getData();
                if (sourceUri != null) {
                    String mimeType = getContentResolver().getType(sourceUri);
                    if (mimeType != null && (mimeType.equals("image/jpeg") || mimeType.equals("image/png"))) {
                        try {
                            getContentResolver().takePersistableUriPermission(sourceUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startCrop(sourceUri);
                        } catch (Exception e) {
                            Log.e(TAG, "Failed to persist source URI permission: " + e.getMessage(), e);
                            Toast.makeText(this, "Cannot access image. Permission Denied.", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        Toast.makeText(this, "Please select a JPEG or PNG image.", Toast.LENGTH_SHORT).show();
                    }
                }
            }
        });

        // Initialize uCrop
        uCropLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                Uri resultUri = UCrop.getOutput(result.getData());
                if (resultUri != null) {
                    try {
                        profilePicUri = resultUri.toString();
                        profilePic.setImageURI(resultUri);
                        if ("content".equals(resultUri.getScheme())) {
                            getContentResolver().takePersistableUriPermission(resultUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        }
                        Log.d(TAG, "Profile picture set: " + profilePicUri);
                    } catch (Exception e) {
                        Log.e(TAG, "Failed to process cropped image: " + e.getMessage(), e);
                    }
                }
            }
        });

        // Set up edit picture button with dropdown
        editPicButton.setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(this, editPicButton);
            popup.getMenu().add("Edit");
            popup.getMenu().add("Reset");
            popup.setOnMenuItemClickListener(item -> {
                if (item.getTitle().equals("Edit")) {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("image/*");
                    imagePickerLauncher.launch(intent);
                    Log.d(TAG, "Opening image picker");
                } else if (item.getTitle().equals("Reset")) {
                    profilePicUri = null;
                    profilePic.setImageResource(android.R.drawable.ic_menu_gallery);
                    Log.d(TAG, "Reset profile picture to ic_menu_gallery");
                }
                return true;
            });
            popup.show();
        });

        savePersonaButton.setOnClickListener(v -> {
            String contactName = nameInput.getText().toString().trim();
            String contactNumber = numberInput.getText().toString().trim();

            if (contactName.isEmpty()) {
                Toast.makeText(this, "Name cannot be empty.", Toast.LENGTH_SHORT).show();
                return;
            }

            if (!contactNumber.matches("\\d+")) {
                Toast.makeText(this, "Only numeric digits (0-9) allowed.", Toast.LENGTH_SHORT).show();
                return;
            }

            if (contactNumber.length() != 10) {
                Toast.makeText(this, "Number must be 10 digits.", Toast.LENGTH_SHORT).show();
                return;
            }

            executor.execute(() -> {
                String formattedContactNumber = formatNumber(contactNumber);
                // Check if contact number exists
                Persona existingPersona = db.chatDao().getPersonaByNumber(formattedContactNumber);
                if (existingPersona != null) {
                    runOnUiThread(() ->
                            Toast.makeText(this, "Contact number already exists!", Toast.LENGTH_SHORT).show()
                    );
                    return;
                }

                // Get profile for user persona details
                Profile profile = db.chatDao().getProfile();
                if (profile == null) {
                    runOnUiThread(() ->
                            Toast.makeText(this, "Error: Profile not initialized.", Toast.LENGTH_SHORT).show()
                    );
                    return;
                }

                // Generate new contactId
                int newContactId = db.chatDao().getMaxContactId() + 1;

                // Create personas
                Persona contactPersona = new Persona(contactName, formattedContactNumber, profilePicUri, newContactId);
                Persona userPersona = new Persona(
                        profile.name != null ? profile.name : "Me",
                        profile.number != null ? profile.number : "123-456-7890",
                        profile.profilePicUri,
                        newContactId
                );

                // Insert personas
                db.chatDao().insertPersona(contactPersona);
                db.chatDao().insertPersona(userPersona);

                runOnUiThread(() -> {
                    Intent intent = new Intent(CreatePersonaActivity.this, ChatActivity.class);
                    intent.putExtra("CONTACT_ID", newContactId);
                    intent.putExtra("INITIAL_PERSONA", "contact");
                    startActivity(intent);
                    finish();
                });
            });
        });
    }

    private void startCrop(Uri sourceUri) {
        File cropFile = new File(getCacheDir(), "cropped_image_" + System.currentTimeMillis() + ".jpg");
        Uri destinationUri = FileProvider.getUriForFile(this, "com.example.mymessenger.fileprovider", cropFile);
        UCrop uCrop = UCrop.of(sourceUri, destinationUri)
                .withAspectRatio(1, 1)
                .withMaxResultSize(512, 512);
        UCrop.Options options = new UCrop.Options();
        options.setCircleDimmedLayer(true);
        options.setShowCropGrid(true);
        uCrop.withOptions(options);
        uCropLauncher.launch(uCrop.getIntent(this));
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private String formatNumber(String number) {
        number = number.replaceAll("[^0-9]", "");
        if (number.length() >= 10) {
            return String.format("%s-%s-%s", number.substring(0, 3), number.substring(3, 6), number.substring(6, 10));
        }
        return number;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }
}