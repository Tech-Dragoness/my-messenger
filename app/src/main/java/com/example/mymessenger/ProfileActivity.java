package com.example.mymessenger;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.Spanned;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.yalantis.ucrop.UCrop;
import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import androidx.core.content.FileProvider;

public class ProfileActivity extends AppCompatActivity {
    private ImageView profilePicture;
    private ImageButton editPictureButton;
    private TextView nameText;
    private EditText nameEdit;
    private ImageButton editNameButton;
    private LinearLayout nameButtons;
    private Button saveNameButton;
    private Button cancelNameButton;
    private TextView numberText;
    private EditText numberEdit;
    private ImageButton editNumberButton;
    private LinearLayout numberButtons;
    private Button saveNumberButton;
    private Button cancelNumberButton;
    private ImageButton backButton;
    private ChatDatabase db;
    private ExecutorService executor = Executors.newSingleThreadExecutor();
    private ActivityResultLauncher<Intent> imagePickerLauncher;
    private ActivityResultLauncher<Intent> uCropLauncher;
    private String currentProfilePicUri;
    private String originalName;
    private String originalNumber;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        profilePicture = findViewById(R.id.profilePicture);
        editPictureButton = findViewById(R.id.editPictureButton);
        nameText = findViewById(R.id.nameText);
        nameEdit = findViewById(R.id.nameEdit);
        editNameButton = findViewById(R.id.editNameButton);
        nameButtons = findViewById(R.id.nameButtons);
        saveNameButton = findViewById(R.id.saveNameButton);
        cancelNameButton = findViewById(R.id.cancelNameButton);
        numberText = findViewById(R.id.numberText);
        numberEdit = findViewById(R.id.numberEdit);
        editNumberButton = findViewById(R.id.editNumberButton);
        numberButtons = findViewById(R.id.numberButtons);
        saveNumberButton = findViewById(R.id.saveNumberButton);
        cancelNumberButton = findViewById(R.id.cancelNumberButton);
        backButton = findViewById(R.id.backButton);

        db = ChatDatabase.getDatabase(this);

        // Name input filter: max 20 chars, block null character
        nameEdit.setFilters(new InputFilter[] {
                new InputFilter.LengthFilter(20),
                (source, start, end, dest, dstart, dend) -> {
                    for (int i = start; i < end; i++) {
                        if (source.charAt(i) == '\0') {
                            return "";
                        }
                    }
                    return null;
                }
        });

        // Number input filter: max 10 digits, digits only
        numberEdit.setFilters(new InputFilter[] {
                new InputFilter.LengthFilter(10),
                (source, start, end, dest, dstart, dend) -> {
                    for (int i = start; i < end; i++) {
                        if (!Character.isDigit(source.charAt(i))) {
                            return "";
                        }
                    }
                    return null;
                }
        });

        // Back button
        backButton.setOnClickListener(v -> {
            setResult(RESULT_OK);
            finish();
        });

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
                            Log.e("ProfileActivity", "Failed to persist source URI permission: " + e.getMessage(), e);
                            runOnUiThread(() -> Toast.makeText(this, "Cannot access image. Permission Denied.", Toast.LENGTH_SHORT).show());
                        }
                    } else {
                        new AlertDialog.Builder(this)
                                .setTitle("Invalid Image")
                                .setMessage("Please select a JPEG or PNG or JPEG image.")
                                .setPositiveButton("OK", null)
                                .show();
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
                        // Save profile first to ensure data persistence
                        currentProfilePicUri = resultUri.toString();
                        profilePicture.setImageURI(resultUri);
                        saveProfile();
                        // Only persist permission for content:// URIs
                        if ("content".equals(resultUri.getScheme())) {
                            getContentResolver().takePersistableUriPermission(resultUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        } else {
                            Log.d("ProfileActivity", "Skipping URI permission for scheme: " + resultUri.getScheme());
                        }
                    } catch (Exception e) {
                        Log.e("ProfileActivity", "Failed to process cropped image: " + e.getMessage(), e);
                    }
                } else {
                    Log.e("ProfileActivity", "UCrop returned null resultUri");
                }
            } else {
                Log.d("ProfileActivity", "UCrop cancelled or failed: resultCode=" + result.getResultCode());
            }
        });

        // Load profile
        executor.execute(() -> {
            Profile profile = db.chatDao().getProfile();
            if (profile == null) {
                profile = new Profile("Me", "123-456-7890", null);
                db.chatDao().insertProfile(profile);
            }
            Profile finalProfile = profile;
            runOnUiThread(() -> {
                nameText.setText(finalProfile.name);
                nameEdit.setText(finalProfile.name);
                numberText.setText(finalProfile.number);
                numberEdit.setText(finalProfile.number.replace("-", ""));
                if (finalProfile.profilePicUri != null) {
                    profilePicture.setImageURI(Uri.parse(finalProfile.profilePicUri));
                }
                currentProfilePicUri = finalProfile.profilePicUri;
                originalName = finalProfile.name;
                originalNumber = finalProfile.number;
            });
        });

        // Picture editing
        editPictureButton.setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(this, v);
            popup.getMenu().add(0, 1, 0, "Edit");
            popup.getMenu().add(0, 2, 0, "Reset");
            popup.setOnMenuItemClickListener(item -> {
                switch (item.getItemId()) {
                    case 1: // Edit
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("image/*");
                        imagePickerLauncher.launch(intent);
                        return true;
                    case 2: // Reset
                        profilePicture.setImageResource(android.R.drawable.ic_menu_gallery);
                        currentProfilePicUri = null;
                        saveProfile();
                        return true;
                    default:
                        return false;
                }
            });
            popup.show();
        });

        // Name editing
        editNameButton.setOnClickListener(v -> {
            nameText.setVisibility(View.GONE);
            nameEdit.setVisibility(View.VISIBLE);
            nameButtons.setVisibility(View.VISIBLE);
            editNameButton.setVisibility(View.GONE);
            nameEdit.requestFocus();
        });

        saveNameButton.setOnClickListener(v -> {
            String newName = nameEdit.getText().toString().trim();
            if (newName.isEmpty()) {
                Toast.makeText(this, "Name cannot be empty.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (newName.length() > 20) {
                Toast.makeText(this, "Name must be 1-20 characters.", Toast.LENGTH_SHORT).show();
                return;
            }
            originalName = newName;
            nameText.setText(newName);
            nameEdit.setText(newName);
            nameText.setVisibility(View.VISIBLE);
            nameEdit.setVisibility(View.GONE);
            nameButtons.setVisibility(View.GONE);
            editNameButton.setVisibility(View.VISIBLE);
            saveProfile();
        });

        cancelNameButton.setOnClickListener(v -> {
            nameEdit.setText(originalName);
            nameText.setVisibility(View.VISIBLE);
            nameEdit.setVisibility(View.GONE);
            nameButtons.setVisibility(View.GONE);
            editNameButton.setVisibility(View.VISIBLE);
        });

        // Number editing
        editNumberButton.setOnClickListener(v -> {
            numberText.setVisibility(View.GONE);
            numberEdit.setVisibility(View.VISIBLE);
            numberButtons.setVisibility(View.VISIBLE);
            editNumberButton.setVisibility(View.GONE);
            numberEdit.requestFocus();
        });

        saveNumberButton.setOnClickListener(v -> {
            String newNumber = numberEdit.getText().toString().trim();
            if (!newNumber.matches("^[0-9]{10}$")) {
                Toast.makeText(this, "Phone number must be exactly 10 digits.", Toast.LENGTH_SHORT).show();
                return;
            }
            String formattedNumber = formatPhoneNumber(newNumber);
            originalNumber = formattedNumber;
            numberText.setText(formattedNumber);
            numberEdit.setText(newNumber);
            numberText.setVisibility(View.VISIBLE);
            numberEdit.setVisibility(View.GONE);
            numberButtons.setVisibility(View.GONE);
            editNumberButton.setVisibility(View.VISIBLE);
            saveProfile();
        });

        cancelNumberButton.setOnClickListener(v -> {
            numberEdit.setText(originalNumber.replace("-", ""));
            numberText.setVisibility(View.VISIBLE);
            numberEdit.setVisibility(View.GONE);
            numberButtons.setVisibility(View.GONE);
            editNumberButton.setVisibility(View.VISIBLE);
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

    private void saveProfile() {
        executor.execute(() -> {
            try {
                Profile currentProfile = db.chatDao().getProfile();
                if (currentProfile == null) {
                    currentProfile = new Profile("Me", "123-456-7890", null);
                    currentProfile.id = 1;
                    db.chatDao().insertProfile(currentProfile);
                    Log.d("ProfileActivity", "Inserted default profile");
                }
                String oldNumber = currentProfile.number != null ? currentProfile.number : "";
                String newNumber = formatPhoneNumber(numberEdit.getText().toString().trim());
                String newName = nameText.getText().toString().trim();
                db.chatDao().updateProfile(newName, newNumber, currentProfilePicUri);
                Log.d("ProfileActivity", "Updated profile: name=" + newName + ", number=" + newNumber + ", picUri=" + currentProfilePicUri);
                if (!newNumber.isEmpty() && !newNumber.equals(oldNumber) && !oldNumber.isEmpty()) {
                    List<Persona> personas = db.chatDao().getAllPersonas();
                    for (Persona p : personas) {
                        if (p.number != null && p.number.equals(oldNumber)) {
                            db.chatDao().updatePersonaNumberById(p.id, newNumber);
                            Log.d("ProfileActivity", "Updated persona id=" + p.id + ", name=" + p.name + ", number to " + newNumber);
                        }
                    }
                } else if (oldNumber.isEmpty()) {
                    Log.w("ProfileActivity", "Old profile number empty, skipping persona updates");
                }
                runOnUiThread(() -> {
                    Intent result = new Intent();
                    result.putExtra("PROFILE_UPDATED", true);
                    setResult(RESULT_OK, result);
                });
            } catch (Exception e) {
                Log.e("ProfileActivity", "Failed to save profile: " + e.getMessage(), e);
            }
        });
    }

    private String formatPhoneNumber(String number) {
        if (number.length() == 10) {
            return number.substring(0, 3) + "-" + number.substring(3, 6) + "-" + number.substring(6);
        }
        return number;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }
}