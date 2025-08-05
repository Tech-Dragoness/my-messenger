package com.example.mymessenger;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "profile")
public class Profile {
    @PrimaryKey
    public int id = 1; // Fixed ID for single user profile
    public String name;
    public String number;
    public String profilePicUri;

    public Profile(String name, String number, String profilePicUri) {
        this.name = name;
        this.number = number;
        this.profilePicUri = profilePicUri;
    }
}