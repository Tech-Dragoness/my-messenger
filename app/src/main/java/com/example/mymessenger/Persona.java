package com.example.mymessenger;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "personas")
public class Persona {
    @PrimaryKey(autoGenerate = true)
    public int id;
    public String name;
    public String number;
    public String profilePicUri;
    public int contactId; // New: Links to contact's Profile id or another Persona id

    public Persona(String name, String number, String profilePicUri, int contactId) {
        this.name = name;
        this.number = number;
        this.profilePicUri = profilePicUri;
        this.contactId = contactId;
    }

    public String getPersonaName() {
        return this.name;
    }
}