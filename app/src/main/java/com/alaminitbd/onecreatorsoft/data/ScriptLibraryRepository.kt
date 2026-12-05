package com.alaminitbd.onecreatorsoft.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class ScriptLibraryRepository(private val dao: ScriptLibraryDao) {

    val allScripts: Flow<List<ScriptLibraryEntity>> = dao.getAllScripts()
    val favoriteScripts: Flow<List<ScriptLibraryEntity>> = dao.getFavoriteScripts()

    fun searchScripts(query: String): Flow<List<ScriptLibraryEntity>> {
        return dao.searchScripts(query)
    }

    fun getScriptsByCategory(category: String): Flow<List<ScriptLibraryEntity>> {
        return dao.getScriptsByCategory(category)
    }

    suspend fun getScriptById(id: String): ScriptLibraryEntity? {
        return withContext(Dispatchers.IO) {
            dao.getScriptById(id)
        }
    }

    suspend fun saveScript(script: ScriptLibraryEntity) {
        withContext(Dispatchers.IO) {
            dao.insertScript(script.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun updateScript(script: ScriptLibraryEntity) {
        withContext(Dispatchers.IO) {
            dao.updateScript(script.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun setFavorite(id: String, isFavorite: Boolean) {
        withContext(Dispatchers.IO) {
            dao.setFavorite(id, isFavorite)
        }
    }

    suspend fun updateLastReadPosition(id: String, position: Float) {
        withContext(Dispatchers.IO) {
            dao.updateLastReadPosition(id, position)
        }
    }

    suspend fun deleteScript(script: ScriptLibraryEntity) {
        withContext(Dispatchers.IO) {
            dao.deleteScript(script)
        }
    }

    suspend fun duplicateScript(script: ScriptLibraryEntity) {
        withContext(Dispatchers.IO) {
            val duplicated = script.copy(
                id = java.util.UUID.randomUUID().toString(),
                title = "${script.title} (Copy)",
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            dao.insertScript(duplicated)
        }
    }

    suspend fun seedDefaultScriptsIfNeeded() {
        withContext(Dispatchers.IO) {
            // Check if empty by inserting defaults if needed
            val initialSamples = listOf(
                ScriptLibraryEntity(
                    id = "default-gojol-bn-01",
                    title = "সালাম সালাম হাজার সালাম",
                    content = "সালাম সালাম হাজার সালাম,\nসকল শহীদ স্মরণে,\nআমার হৃদয় উপত্যকায়,\nরক্তের ঢেউরণে...\n\nবাংলার মাটি বাংলার জল,\nআহা হে, কত সুন্দর গো,\nমোদের গরব মোদের আশা,\nআ মরি বাংলা ভাষা!",
                    category = "Gojol",
                    language = "bn",
                    author = "আব্দুল লতিফ",
                    description = "ঐতিহাসিক বাংলা গান ও গজল",
                    isFavorite = true,
                    tags = "nasheed, bangla, heritage"
                ),
                ScriptLibraryEntity(
                    id = "default-podcast-ar-01",
                    title = "تطلعات الصباح - بودكاست",
                    content = "مرحباً بكم مستمعينا الكرام في حلقة جديدة من برنامج تطلعات الصباح.\nاليوم سنناقش أهمية الإنتاج الرقمي وكيفية صناعة المحتوى الهادف عبر المنصات الحديثة.\n\nتابعونا بعد الفاصل لتعرفوا التفاصيل كاملة.",
                    category = "Podcast",
                    language = "ar",
                    author = "ألامين الإداري",
                    description = "مقدمة حلقة الإذاعة والبودكاست الصباحي",
                    isFavorite = false,
                    tags = "podcast, arabic, broadcast"
                ),
                ScriptLibraryEntity(
                    id = "default-podcast-en-01",
                    title = "Professional Podcast Intro - Tech Trends",
                    content = "Welcome back to Tech Trends Weekly. I'm your host, Alamin. Today we are exploring the future of mobile content creation, on-device AI tools, and immersive video production.\n\nLet's dive straight into our top stories for this week.",
                    category = "Podcast",
                    language = "en",
                    author = "Alamin ITBD",
                    description = "Standard English podcast episode intro script",
                    isFavorite = true,
                    tags = "podcast, tech, english"
                ),
                ScriptLibraryEntity(
                    id = "default-poetry-bn-01",
                    title = "বিদায়ের বেলা - আবৃত্তি",
                    content = "সাঁঝের আকাশে যখন মেঘ জমে,\nতোমার কথা মনে পড়ে মনে...\nরাতের তারারা মিটমিট করে হাসে,\nস্মৃতিগুলো আজও কাছে আসে।",
                    category = "Poetry",
                    language = "bn",
                    author = "কাজী নজরুল ইসলাম (অনুপ্রাণিত)",
                    description = "আবেগঘন কবিতা আবৃত্তি স্ক্রিপ্ট",
                    isFavorite = false,
                    tags = "poetry, recitation, bangla"
                )
            )

            for (sample in initialSamples) {
                // Insert only if title doesn't exist
                val existing = dao.getScriptById(sample.id)
                if (existing == null) {
                    dao.insertScript(sample)
                }
            }
        }
    }
}
