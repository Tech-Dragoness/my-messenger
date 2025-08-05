package com.example.mymessenger;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

import de.hdodenhof.circleimageview.CircleImageView;

public class PersonaAdapter extends RecyclerView.Adapter<PersonaAdapter.PersonaViewHolder> {
    private static final String TAG = "PersonaAdapter";
    private List<Persona> personas;
    private final OnPersonaClickListener listener;
    private final OnPersonaLongClickListener longClickListener;

    public interface OnPersonaClickListener {
        void onPersonaClick(int personaId);
    }

    public interface OnPersonaLongClickListener {
        void onPersonaLongClick(int personaId);
    }

    public PersonaAdapter(List<Persona> personas, OnPersonaClickListener listener, OnPersonaLongClickListener longClickListener) {
        this.personas = new ArrayList<>(personas); // Defensive copy
        this.listener = listener;
        this.longClickListener = longClickListener;
        Log.d(TAG, "Adapter initialized with " + personas.size() + " personas");
    }

    @NonNull
    @Override
    public PersonaViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_persona, parent, false);
        return new PersonaViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PersonaViewHolder holder, int position) {
        Persona persona = personas.get(position);
        // Log persona details for debugging
        Log.d(TAG, "Binding persona: id=" + persona.id + ", name=" + persona.name + ", number=" + persona.number + ", contactId=" + persona.contactId);

        // Handle null/empty name and number
        holder.nameText.setText(persona.name != null && !persona.name.isEmpty() ? persona.name : "Unknown Contact");
        holder.numberText.setText(persona.number != null && !persona.number.isEmpty() ? persona.number : "No Number");
// Handle profile picture
        if (persona.profilePicUri != null) {
            try {
                Bitmap bitmap;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    bitmap = BitmapFactory.decodeStream(holder.itemView.getContext().getContentResolver().openInputStream(Uri.parse(persona.profilePicUri)));
                } else {
                    bitmap = MediaStore.Images.Media.getBitmap(holder.itemView.getContext().getContentResolver(), Uri.parse(persona.profilePicUri));
                }
                holder.image_persona.setImageBitmap(bitmap);
            } catch (Exception e) {
                Log.e(TAG, "Failed to load profile picture for persona id=" + persona.id + ": " + e.getMessage(), e);
                holder.image_persona.setImageResource(android.R.drawable.ic_menu_gallery);
            }
        } else {
            holder.image_persona.setImageResource(android.R.drawable.ic_menu_gallery);
        }

        holder.itemView.setOnClickListener(v -> {
            Log.d(TAG, "Clicked persona: id=" + persona.id + ", contactId=" + persona.contactId);
            listener.onPersonaClick(persona.id);
        });
        holder.itemView.setOnLongClickListener(v -> {
            Log.d(TAG, "Long-clicked persona: id=" + persona.id + ", contactId=" + persona.contactId);
            longClickListener.onPersonaLongClick(persona.id);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return personas.size();
    }

    public void updateList(List<Persona> newList) {
        Log.d(TAG, "Updating list: oldSize=" + personas.size() + ", newSize=" + newList.size());
        personas = new ArrayList<>(newList); // Defensive copy
        notifyDataSetChanged();
    }

    static class PersonaViewHolder extends RecyclerView.ViewHolder {
        TextView nameText;
        TextView numberText;
        CircleImageView image_persona;

        PersonaViewHolder(View view) {
            super(view);
            nameText = view.findViewById(R.id.personaName);
            numberText = view.findViewById(R.id.text_persona_number);
            image_persona = view.findViewById(R.id.image_persona_avatar);
        }
    }
}