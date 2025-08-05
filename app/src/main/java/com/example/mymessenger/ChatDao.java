package com.example.mymessenger;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

@Dao
public interface ChatDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertMessage(ChatMessage message);

    @Query("DELETE FROM chat_messages WHERE personaId = :personaId")
    void deleteMessagesForPersona(int personaId);

    @Query("DELETE FROM personas WHERE id = :personaId")
    void deletePersona(int personaId);

    @Query("UPDATE chat_messages SET message = :message, sender = :sender, isStarred = :starred WHERE id = :id")
    void updateMessage(int id, String message, String sender, boolean starred);

    @Query("DELETE FROM chat_messages WHERE id = :id")
    void deleteMessage(int id);

    @Query("DELETE FROM call_records WHERE personaId = :personaId")
    void deleteCallRecordsForPersona(int personaId);

    @Query("UPDATE personas SET number = :number WHERE number = :originalNumber AND id != :personaId")
    void updatePersonasNumber(String originalNumber, String number, int personaId);

    @Query("SELECT * FROM chat_messages WHERE personaId = :personaId ORDER BY timestamp ASC")
    List<ChatMessage> getMessagesForPersona(int personaId);

    @Query("UPDATE chat_messages SET isStarred = :starred WHERE id = :messageId")
    void updateStarred(int messageId, boolean starred);

    @Query("SELECT * FROM personas WHERE number = :number LIMIT 1")
    Persona getPersonaByNumber(String number);

    @Query("SELECT * FROM chat_messages WHERE isStarred = 1 ORDER BY timestamp ASC")
    List<ChatMessage> getStarredMessages();

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertPersona(Persona persona);

    @Query("SELECT * FROM personas ORDER BY id ASC")
    List<Persona> getAllPersonas();

    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    List<ChatMessage> getAllMessages();

    @Query("DELETE FROM chat_messages WHERE personaId = :personaId")
    void deleteMessagesByPersonaId(int personaId);

    @Query("DELETE FROM personas WHERE id = :personaId")
    void deletePersonaById(int personaId);

    @Query("SELECT * FROM personas WHERE id = :id LIMIT 1")
    Persona getPersonaById(int id);

    @Query("UPDATE chat_messages SET message = :message, sender = :sender, isStarred = :starred WHERE id = :id")
    void updateChatMessage(int id, String message, String sender, boolean starred);

    @Query("DELETE FROM chat_messages WHERE id = :id")
    void deleteMessageById(int id);

    // Profile methods
    @Query("SELECT * FROM profile WHERE id = 1")
    Profile getProfile();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertProfile(Profile profile);

    @Query("UPDATE profile SET name = :name, number = :number, profilePicUri = :profilePicUri WHERE id = 1")
    void updateProfile(String name, String number, String profilePicUri);

    // Update user personas' number without affecting name
    @Query("UPDATE personas SET number = :newNumber WHERE number = (SELECT number FROM profile WHERE id = 1)")
    void updateAllUserPersonasNumber(String newNumber);

    // New methods for contactId
    @Query("SELECT MAX(contactId) FROM personas")
    int getMaxContactId();

    @Query("SELECT * FROM personas WHERE contactId = :contactId")
    List<Persona> getPersonasByContactId(int contactId);

    // Call record methods
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertCallRecord(CallRecord record);

    @Query("SELECT * FROM call_records WHERE personaId = :personaId ORDER BY startTime ASC")
    List<CallRecord> getCallRecordsForPersona(int personaId);

    @Query("SELECT * FROM call_records ORDER BY startTime ASC")
    List<CallRecord> getAllCallRecords();

    @Query("DELETE FROM call_records WHERE personaId = :personaId")
    void deleteCallRecordsById(int personaId);

    @Update
    void updatePersona(Persona persona);

    @Query("SELECT * FROM chat_messages WHERE personaId IN (:personaIds) ORDER BY timestamp ASC")
    List<ChatMessage> getMessagesForPersonaIds(List<Integer> personaIds);

    @Query("SELECT * FROM call_records WHERE personaId IN (:personaIds) ORDER BY startTime ASC")
    List<CallRecord> getCallRecordsForPersonaIds(List<Integer> personaIds);

    @Query("SELECT * FROM personas WHERE id IN (:ids)")
    List<Persona> getPersonasByIds(List<Integer> ids);

    // New methods for contact deletion
    @Query("DELETE FROM personas WHERE contactId = :contactId")
    void deletePersonasByContactId(int contactId);

    @Query("DELETE FROM chat_messages WHERE personaId IN (SELECT id FROM personas WHERE contactId = :contactId)")
    void deleteMessagesByContactId(int contactId);

    @Query("DELETE FROM call_records WHERE personaId IN (SELECT id FROM personas WHERE contactId = :contactId)")
    void deleteCallRecordsByContactId(int contactId);

    @Query("SELECT * FROM personas WHERE contactId = :contactId")
    List<Persona> getAllPersonasByContactId(int contactId);

    @Query("UPDATE personas SET number = :number WHERE number = :originalNumber AND id != :personaId")
    void updatePersonasNumberByNumber(String originalNumber, String number, int personaId);

    @Query("SELECT * FROM personas WHERE number = :number AND contactId = :contactId LIMIT 1")
    Persona getPersonaByNumberAndContactId(String number, int contactId);

    // New methods for clearing tables
    @Query("DELETE FROM personas")
    void deleteAllPersonas();

    @Query("DELETE FROM chat_messages")
    void deleteAllMessages();

    @Query("DELETE FROM call_records")
    void deleteAllCallRecords();

    @Query("UPDATE personas SET number = :newNumber WHERE id = :personaId")
    void updatePersonaNumberById(int personaId, String newNumber);

    @Query("UPDATE chat_messages SET personaId = :personaId WHERE id = :messageId")
    void updateMessagePersonaId(int messageId, int personaId);
}