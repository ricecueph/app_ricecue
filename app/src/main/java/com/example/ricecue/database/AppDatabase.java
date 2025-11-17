package com.example.ricecue.database;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

/**
 * Room Database for the application
 * Handles local storage of image metadata and scan records
 */
@Database(entities = {ImageMetadata.class, ScanRecord.class, RescanRecord.class}, version = 8, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {
    
    private static final String DATABASE_NAME = "ricecue_database";
    private static AppDatabase instance;
    
    public abstract ImageDao imageDao();
    public abstract ScanRecordDao scanRecordDao();
    public abstract RescanRecordDao rescanRecordDao();
    
    public static synchronized AppDatabase getInstance(Context context) {
        if (instance == null) {
            instance = Room.databaseBuilder(
                    context.getApplicationContext(),
                    AppDatabase.class,
                    DATABASE_NAME
            )
            .fallbackToDestructiveMigration()
            .build();
        }
        return instance;
    }
}
