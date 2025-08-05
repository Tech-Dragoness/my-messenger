package com.example.mymessenger;

import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "chat_messages",
        foreignKeys = @ForeignKey(
                entity = Persona.class,
                parentColumns = "id",
                childColumns = "personaId",
                onDelete = ForeignKey.CASCADE // Deletes messages when persona is deleted
        )
)
public class ChatMessage {
    @PrimaryKey(autoGenerate = true)
    public int id;
    public int personaId; // Foreign key to associate messages with a persona
    public String sender = "";  // "user" or "contact"
    public String message = "";
    public long timestamp = 0;
    public boolean isStarred = false;

    // New constructor with starred parameter
    public ChatMessage(int personaId, String sender, String message, long timestamp, boolean isStarred) {
        this.personaId = personaId;
        this.sender = sender;
        this.message = message;
        this.timestamp = timestamp;
        this.isStarred = isStarred;
    }

    // Getters and Setters
    public String getSender() { return sender; }
    public String getText() { return message; }
    public long getTimestamp() { return timestamp; }
    public boolean isStarred() { return isStarred; }

    public void setStarred(boolean starred) { this.isStarred = starred; }
    public void setText(String text) { this.message = text; }
    public void setSender(String sender) { this.sender = sender; }
}