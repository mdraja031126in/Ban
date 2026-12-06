package com.example.io

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
  CREATE,
  UPDATE,
  DELETE,
  LIST,
  GET,
  WRITE
}

data class AuthUserInfo(
  val userId: String?,
  val email: String?,
  val emailVerified: Boolean?,
  val isAnonymous: Boolean?,
  val tenantId: String?,
  val providerInfo: List<Map<String, Any?>>
)

data class FirestoreErrorInfo(
  val error: String,
  val operationType: OperationType,
  val path: String?,
  val authInfo: AuthUserInfo
)

fun handleFirestoreError(error: Exception, operationType: OperationType, path: String?): Nothing {
  val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
  val providerInfo = currentUser?.providerData?.map { p ->
    mapOf(
      "providerId" to p.providerId,
      "displayName" to p.displayName,
      "email" to p.email,
      "photoUrl" to p.photoUrl?.toString()
    )
  } ?: emptyList()

  val authInfo = AuthUserInfo(
    userId = currentUser?.uid,
    email = currentUser?.email,
    emailVerified = currentUser?.isEmailVerified,
    isAnonymous = currentUser?.isAnonymous,
    tenantId = currentUser?.tenantId,
    providerInfo = providerInfo
  )

  val errInfo = FirestoreErrorInfo(
    error = error.message ?: error.toString(),
    operationType = operationType,
    path = path,
    authInfo = authInfo
  )

  val jsonObj = JSONObject().apply {
    put("error", errInfo.error)
    put("operationType", errInfo.operationType.name.lowercase())
    put("path", errInfo.path ?: JSONObject.NULL)
    put("authInfo", JSONObject().apply {
      put("userId", errInfo.authInfo.userId ?: JSONObject.NULL)
      put("email", errInfo.authInfo.email ?: JSONObject.NULL)
      put("emailVerified", errInfo.authInfo.emailVerified ?: JSONObject.NULL)
      put("isAnonymous", errInfo.authInfo.isAnonymous ?: JSONObject.NULL)
      put("tenantId", errInfo.authInfo.tenantId ?: JSONObject.NULL)
      val arr = JSONArray()
      errInfo.authInfo.providerInfo.forEach { map ->
        val mObj = JSONObject()
        map.forEach { (k, v) -> mObj.put(k, v ?: JSONObject.NULL) }
        arr.put(mObj)
      }
      put("providerInfo", arr)
    })
  }
  val jsonString = jsonObj.toString()
  Log.e("FirestoreError", "Firestore Error: $jsonString", error)
  throw RuntimeException("Firestore Error: $jsonString", error)
}
