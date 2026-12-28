package com.example.data.cloud

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(
    error: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()

    val providerArray = JSONArray()
    currentUser?.providerData?.forEach { provider ->
        providerArray.put(
            JSONObject().apply {
                put("providerId", provider.providerId)
                put("displayName", provider.displayName ?: JSONObject.NULL)
                put("email", provider.email ?: JSONObject.NULL)
                put("photoUrl", provider.photoUrl?.toString() ?: JSONObject.NULL)
            }
        )
    }

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid ?: JSONObject.NULL)
        put("email", currentUser?.email ?: JSONObject.NULL)
        put("emailVerified", currentUser?.isEmailVerified ?: false)
        put("isAnonymous", currentUser?.isAnonymous ?: false)
        put("tenantId", currentUser?.tenantId ?: JSONObject.NULL)
        put("providerInfo", providerArray)
    }

    val payload = JSONObject().apply {
        put("error", error.message ?: error.toString())
        put("operationType", operationType.value)
        put("path", path ?: JSONObject.NULL)
        put("authInfo", authInfoJson)
    }

    val serialized = payload.toString()
    Log.e("FirestoreError", "Firestore Error: $serialized", error)
    return serialized
}
