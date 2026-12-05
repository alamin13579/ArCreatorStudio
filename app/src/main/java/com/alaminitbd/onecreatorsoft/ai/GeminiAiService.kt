package com.alaminitbd.onecreatorsoft.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

object GeminiAiService {
    private const val TAG = "GeminiAiService"
    private val model by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    suspend fun generateContent(prompt: String): String {
        val authRes = com.alaminitbd.onecreatorsoft.auth.AuthGateManager.requireAuthenticatedUid()
        if (authRes.isFailure) {
            throw authRes.exceptionOrNull()
                ?: com.alaminitbd.onecreatorsoft.auth.AuthRequiredException("Sign in required to use AI generation.")
        }
        return try {
            withTimeout(60_000L) {
                val response = model.generateContent(prompt)
                response.text ?: "No response generated."
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini generation timed out", e)
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini generation failed", e)
            throw e
        }
    }
}

