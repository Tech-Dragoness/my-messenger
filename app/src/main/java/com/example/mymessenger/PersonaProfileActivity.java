package com.example.mymessenger;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;
import com.yalantis.ucrop.UCrop;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import de.hdodenhof.circleimageview.CircleImageView;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PersonaProfileActivity extends AppCompatActivity {
    private CircleImageView profilePicture;
    private TextView nameText, numberText;
    private EditText nameEdit, numberEdit;
    private ImageButton editPictureButton, editNameButton, editNumberButton;
    private Button saveNameButton, cancelNameButton, saveNumberButton, cancelNumberButton;
    private LinearLayout nameButtons, numberButtons;
    private ChatDatabase db;
    private ExecutorService executor = Executors.newSingleThreadExecutor();
    private Persona persona;
    private Profile profile;
    private boolean isUserProfilePersona;
    private int personaId;
    private ActivityResultLauncher<Intent> imagePickerLauncher;
    private ActivityResultLauncher<Intent> uCropLauncher;
    private String currentProfilePicUri;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_persona_profile);

        db = ChatDatabase.getDatabase(this);

        profilePicture = findViewById(R.id.profilePicture);
        nameText = findViewById(R.id.nameText);
        nameEdit = findViewById(R.id.nameEdit);
        numberText = findViewById(R.id.numberText);
        numberEdit = findViewById(R.id.numberEdit);
        editPictureButton = findViewById(R.id.editPictureButton);
        editNameButton = findViewById(R.id.editNameButton);
        editNumberButton = findViewById(R.id.editNumberButton);
        saveNameButton = findViewById(R.id.saveNameButton);
        cancelNameButton = findViewById(R.id.cancelNameButton);
        saveNumberButton = findViewById(R.id.saveNumberButton);
        cancelNumberButton = findViewById(R.id.cancelNumberButton);
        nameButtons = findViewById(R.id.nameButtons);
        numberButtons = findViewById(R.id.numberButtons);
        ImageButton backButton = findViewById(R.id.backButton);

        personaId = getIntent().getIntExtra("PERSONA_ID", -1);
        isUserProfilePersona = getIntent().getBooleanExtra("IS_USER_PROFILE_PERSONA", false);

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
                            Log.e("PersonaProfileActivity", "Failed to persist source URI permission: " + e.getMessage(), e);
                            Toast.makeText(this, "Cannot access image. Permission denied.", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        new AlertDialog.Builder(this)
                                .setTitle("Invalid Image")
                                .setMessage("Please select a JPEG or PNG image.")
                                .setPositiveButton("OK", null)
                                .show();
                    }
                }
            }
        });

        uCropLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                Uri resultUri = UCrop.getOutput(result.getData());
                if (resultUri != null) {
                    try {
                        currentProfilePicUri = resultUri.toString();
                        profilePicture.setImageURI(resultUri);
                        executor.execute(() -> {
                            if (persona != null) {
                                persona.profilePicUri = currentProfilePicUri;
                                db.chatDao().updatePersona(persona);
                                runOnUiThread(() -> {
                                    Intent resultIntent = new Intent();
                                    resultIntent.putExtra("PERSONA_ID", personaId);
                                    resultIntent.putExtra("IS_USER_PROFILE_PERSONA", isUserProfilePersona);
                                    resultIntent.putExtra("name", persona.name != null ? persona.name : "Me");
                                    resultIntent.putExtra("number", persona.number != null ? persona.number : (profile != null ? profile.number : ""));
                                    resultIntent.putExtra("PERSONA_PIC_URI", persona.profilePicUri);
                                    setResult(RESULT_OK, resultIntent);
                                });
                            }
                        });
                        if ("content".equals(resultUri.getScheme())) {
                            getContentResolver().takePersistableUriPermission(resultUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        }
                    } catch (Exception e) {
                        Log.e("PersonaProfileActivity", "Failed to process cropped image: " + e.getMessage(), e);
                        Toast.makeText(this, "Failed to set profile picture.", Toast.LENGTH_SHORT).show();
                    }
                } else {
                    Toast.makeText(this, "Failed to crop image.", Toast.LENGTH_SHORT).show();
                }
            }
        });

        executor.execute(() -> {
            persona = personaId != -1 ? db.chatDao().getPersonaById(personaId) : null;
            profile = db.chatDao().getProfile();
            runOnUiThread(() -> {
                if (profile == null) {
                    new AlertDialog.Builder(this)
                            .setTitle("Error")
                            .setMessage("Profile not initialized.")
                            .setPositiveButton("OK", (dialog, which) -> finish())
                            .show();
                    return;
                }

                String displayName, displayNumber, displayPicUri;
                if (isUserProfilePersona && persona != null) {
                    // Contact persona
                    displayName = persona.name != null && !persona.name.isEmpty() ? persona.name : "Unknown";
                    displayNumber = persona.number != null ? persona.number : "";
                    displayPicUri = persona.profilePicUri;
                } else if (persona != null) {
                    // Non-contact persona (user persona)
                    displayName = persona.name != null && !persona.name.isEmpty() ? persona.name : "Me";
                    displayNumber = persona.number != null ? persona.number : (profile.number != null ? profile.number : "");
                    displayPicUri = persona.profilePicUri;
                } else {
                    // Fallback if persona is null (should not occur)
                    displayName = "Me";
                    displayNumber = profile.number != null ? profile.number : "";
                    displayPicUri = null;
                }

                nameText.setText(displayName);
                nameEdit.setText(displayName);
                numberText.setText(displayNumber);
                numberEdit.setText(displayNumber.replace("-", ""));
                if (displayPicUri != null) {
                    currentProfilePicUri = displayPicUri;
                    profilePicture.setImageURI(Uri.parse(displayPicUri));
                } else {
                    currentProfilePicUri = null;
                    profilePicture.setImageResource(android.R.drawable.ic_menu_gallery);
                }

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
                    executor.execute(() -> {
                        if (persona != null) {
                            persona.name = newName;
                            db.chatDao().updatePersona(persona);
                        }
                        runOnUiThread(() -> {
                            nameText.setText(newName);
                            nameText.setVisibility(View.VISIBLE);
                            nameEdit.setVisibility(View.GONE);
                            nameButtons.setVisibility(View.GONE);
                            editNameButton.setVisibility(View.VISIBLE);
                            // Send result to ChatActivity
                            Intent result = new Intent();
                            result.putExtra("PERSONA_ID", personaId);
                            result.putExtra("IS_USER_PROFILE_PERSONA", isUserProfilePersona);
                            result.putExtra("name", newName);
                            result.putExtra("number", persona != null && persona.number != null ? persona.number : (profile != null ? profile.number : ""));
                            result.putExtra("PERSONA_PIC_URI", persona != null ? persona.profilePicUri : null);
                            setResult(RESULT_OK, result);
                        });
                    });
                });

                cancelNameButton.setOnClickListener(v -> {
                    String currentName = persona != null && persona.name != null ? persona.name : "Me";
                    nameEdit.setText(currentName);
                    nameText.setVisibility(View.VISIBLE);
                    nameEdit.setVisibility(View.GONE);
                    nameButtons.setVisibility(View.GONE);
                    editNameButton.setVisibility(View.VISIBLE);
                });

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
                                currentProfilePicUri = null;
                                profilePicture.setImageResource(android.R.drawable.ic_menu_gallery);
                                executor.execute(() -> {
                                    if (persona != null) {
                                        persona.profilePicUri = null;
                                        db.chatDao().updatePersona(persona);
                                        runOnUiThread(() -> {
                                            Intent result = new Intent();
                                            result.putExtra("PERSONA_ID", personaId);
                                            result.putExtra("IS_USER_PROFILE_PERSONA", isUserProfilePersona);
                                            result.putExtra("name", persona.name != null ? persona.name : "Me");
                                            result.putExtra("number", persona.number != null ? persona.number : (profile != null ? profile.number : ""));
                                            result.putExtra("PERSONA_PIC_URI", (String) null);
                                            setResult(RESULT_OK, result);
                                        });
                                    }
                                });
                                return true;
                            default:
                                return false;
                        }
                    });
                    popup.show();
                });

                // Number editing: only for contact persona
                if (isUserProfilePersona && persona != null) {
                    // Contact persona: number editable
                    editNumberButton.setVisibility(View.VISIBLE);
                    numberEdit.setEnabled(true);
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
                        executor.execute(() -> {
                            if (persona != null) {
                                persona.number = formatNumber(newNumber);
                                db.chatDao().updatePersona(persona);
                            }
                            runOnUiThread(() -> {
                                numberText.setText(formatNumber(newNumber));
                                numberText.setVisibility(View.VISIBLE);
                                numberEdit.setVisibility(View.GONE);
                                numberButtons.setVisibility(View.GONE);
                                editNumberButton.setVisibility(View.VISIBLE);
                                // Send result to ChatActivity
                                Intent result = new Intent();
                                result.putExtra("PERSONA_ID", personaId);
                                result.putExtra("IS_USER_PROFILE_PERSONA", isUserProfilePersona);
                                result.putExtra("name", persona != null ? persona.name : "Unknown");
                                result.putExtra("number", formatNumber(newNumber));
                                result.putExtra("PERSONA_PIC_URI", persona != null ? persona.profilePicUri : null);
                                setResult(RESULT_OK, result);
                            });
                        });
                    });
                    cancelNumberButton.setOnClickListener(v -> {
                        String currentNumber = persona != null && persona.number != null ? persona.number : "";
                        numberEdit.setText(currentNumber.replace("-", ""));
                        numberText.setVisibility(View.VISIBLE);
                        numberEdit.setVisibility(View.GONE);
                        numberButtons.setVisibility(View.GONE);
                        editNumberButton.setVisibility(View.VISIBLE);
                    });
                } else {
                    // Non-contact persona: number read-only
                    editNumberButton.setVisibility(View.GONE);
                    numberEdit.setEnabled(false);
                }
            });
        });

        backButton.setOnClickListener(v -> {
            Intent result = new Intent();
            result.putExtra("PERSONA_ID", personaId);
            result.putExtra("IS_USER_PROFILE_PERSONA", isUserProfilePersona);
            String name = isUserProfilePersona && persona != null && persona.name != null ? persona.name :
                    (!isUserProfilePersona && profile != null && profile.name != null ? profile.name : "");
            String number = isUserProfilePersona && persona != null && persona.number != null ? persona.number :
                    (!isUserProfilePersona && profile != null && profile.number != null ? profile.number : "");
            String picUri = isUserProfilePersona && persona != null ? persona.profilePicUri :
                    (!isUserProfilePersona && profile != null ? profile.profilePicUri : null);
            result.putExtra("name", name);
            result.putExtra("number", number);
            result.putExtra("PERSONA_PIC_URI", picUri);
            setResult(RESULT_OK, result);
            finish();
        });
    }

    private void startCrop(Uri sourceUri) {
        File cropFile = new File(getCacheDir(), "cropped_persona_" + System.currentTimeMillis() + ".jpg");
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

    private String formatNumber(String number) {
        if (number.matches("^[0-9]{10}$")) {
            return number.substring(0, 3) + "-" + number.substring(3, 6) + "-" + number.substring(6, 10);
        }
        return number;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }
}