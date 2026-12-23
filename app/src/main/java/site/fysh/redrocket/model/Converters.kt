package site.fysh.redrocket.model

import android.util.Log
import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import com.google.gson.reflect.TypeToken

class Converters {
    private val gson = Gson()
    private val recipientListType = object : TypeToken<List<Recipient>>() {}.type
    private val groupListType = object : TypeToken<List<Group>>() {}.type

    @TypeConverter
    fun fromRecipientList(value: List<Recipient>?): String {
        return gson.toJson(value ?: emptyList<Recipient>())
    }

    @TypeConverter
    fun toRecipientList(value: String?): List<Recipient> {
        if (value == null) return emptyList()
        return try {
            gson.fromJson<List<Recipient>?>(value, recipientListType) ?: emptyList()
        } catch (e: JsonSyntaxException) {
            Log.e("Converters", "Corrupted JSON (${value.length} chars)", e)
            emptyList()
        } catch (e: Exception) {
            Log.e("Converters", "Corrupted JSON (${value.length} chars)", e)
            emptyList()
        }
    }

    @TypeConverter
    fun fromGroupList(value: List<Group>?): String {
        return gson.toJson(value ?: emptyList<Group>())
    }

    @TypeConverter
    fun toGroupList(value: String?): List<Group> {
        if (value == null) return emptyList()
        return try {
            gson.fromJson<List<Group>?>(value, groupListType) ?: emptyList()
        } catch (e: JsonSyntaxException) {
            Log.e("Converters", "Corrupted JSON (${value.length} chars)", e)
            emptyList()
        } catch (e: Exception) {
            Log.e("Converters", "Corrupted JSON (${value.length} chars)", e)
            emptyList()
        }
    }
}
