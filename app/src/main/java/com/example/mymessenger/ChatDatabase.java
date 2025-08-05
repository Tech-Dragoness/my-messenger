package com.example.mymessenger;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

@Database(entities = {ChatMessage.class, Persona.class, Profile.class, CallRecord.class}, version = 11, exportSchema = true)
public abstract class ChatDatabase extends RoomDatabase {
    private static ChatDatabase INSTANCE;
    public abstract ChatDao chatDao();

    public static synchronized ChatDatabase getDatabase(Context context) {
        if (INSTANCE == null) {
            INSTANCE = Room.databaseBuilder(context.getApplicationContext(),
                            ChatDatabase.class, "chat_database")
                    .addCallback(new Callback() {
                        @Override
                        public void onCreate(@NonNull SupportSQLiteDatabase database) {
                            super.onCreate(database);
                            // Insert default profile if none exists
                            new Thread(() -> {
                                ChatDao chatDao = getDatabase(context).chatDao();
                                Profile existingProfile = chatDao.getProfile();
                                if (existingProfile == null) {
                                    Profile defaultProfile = new Profile("Me", "123-456-7890", null);
                                    defaultProfile.id = 1; // Explicitly set id
                                    chatDao.insertProfile(defaultProfile);
                                }
                            }).start();
                        }
                    })
                    .addMigrations(MIGRATION_10_11)
                    .fallbackToDestructiveMigration() // Remove in production
                    .build();
        }
        return INSTANCE;
    }

    static final Migration MIGRATION_10_11 = new Migration(10, 11) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE personas ADD COLUMN contactId INTEGER NOT NULL DEFAULT 0");
        }
    };
}