package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject

enum class FirestoreOperationType(val wireValue: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

object FirebaseErrorHandler {
    private const val TAG = "FirestoreError"

    fun handleFirestoreError(
        error: Throwable,
        operationType: FirestoreOperationType,
        path: String?,
    ): Nothing {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        val providerInfo = JSONArray().apply {
            currentUser?.providerData?.forEach { profile ->
                put(
                    JSONObject().apply {
                        put("providerId", profile.providerId)
                        put("displayName", profile.displayName ?: JSONObject.NULL)
                    },
                )
            }
        }
        val payload = JSONObject().apply {
            put("error", error.message ?: error.toString())
            put("operationType", operationType.wireValue)
            put("path", path ?: JSONObject.NULL)
            put(
                "authInfo",
                JSONObject().apply {
                    put("userId", currentUser?.uid ?: JSONObject.NULL)
                    put("emailVerified", currentUser?.isEmailVerified ?: JSONObject.NULL)
                    put("providerInfo", providerInfo)
                },
            )
        }
        Log.e(TAG, payload.toString(), error)
        throw error
    }

    fun logSafeError(
        error: Throwable,
        operationType: FirestoreOperationType,
        path: String?,
    ) {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        Log.w(
            TAG,
            "op=${operationType.wireValue} path=$path uid=${currentUser?.uid ?: "none"} err=${error.message}",
        )
    }
}
