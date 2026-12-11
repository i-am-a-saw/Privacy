package com.iamasaw.privacy.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import com.iamasaw.privacy.core.database.entity.IncomingReceiptStateEntity

@Dao
interface IncomingReceiptStateDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(receipt: IncomingReceiptStateEntity)
}
