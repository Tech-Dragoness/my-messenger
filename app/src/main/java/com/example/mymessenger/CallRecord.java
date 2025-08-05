package com.example.mymessenger;

import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "call_records",
        foreignKeys = @ForeignKey(
                entity = Persona.class,
                parentColumns = "id",
                childColumns = "personaId",
                onDelete = ForeignKey.CASCADE
        )
)
public class CallRecord {
    @PrimaryKey(autoGenerate = true)
    public int id;
    public int personaId; // Foreign key to associate call with a persona
    public long startTime; // Call start timestamp
    public long duration; // Call duration in seconds (answered calls)
    public long ringDuration; // Ringing duration in seconds (missed/cut calls)
    public String status; // "answered", "missed", "cut"

    public CallRecord(int personaId, long startTime, long duration, long ringDuration, String status) {
        this.personaId = personaId;
        this.startTime = startTime;
        this.duration = duration;
        this.ringDuration = ringDuration;
        this.status = status;
    }
}