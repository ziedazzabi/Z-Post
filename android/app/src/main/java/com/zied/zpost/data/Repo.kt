package com.zied.zpost.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import com.google.firebase.functions.functions
import com.google.firebase.messaging.messaging
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** All Firebase access in one place. */
object Repo {
    const val REGION = "europe-west1"

    private val auth get() = Firebase.auth
    private val db get() = Firebase.firestore
    private val functions get() = Firebase.functions(REGION)

    val uid: String? get() = auth.currentUser?.uid

    fun userFlow(): Flow<FirebaseUser?> = callbackFlow {
        val l = com.google.firebase.auth.FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(l)
        awaitClose { auth.removeAuthStateListener(l) }
    }

    suspend fun signIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun register(email: String, password: String) {
        auth.createUserWithEmailAndPassword(email.trim(), password).await()
    }

    fun signOut() = auth.signOut()

    fun accountsFlow(uid: String): Flow<Map<String, Account>> = callbackFlow {
        val reg = db.collection("users").document(uid).collection("accounts").addSnapshotListener { snap, _ ->
            if (snap != null) {
                trySend(snap.documents.associate { d ->
                    d.id to Account(
                        platform = d.id,
                        name = d.getString("name") ?: d.id,
                        username = d.getString("username"),
                        needsReconnect = d.getBoolean("needsReconnect") == true,
                    )
                })
            }
        }
        awaitClose { reg.remove() }
    }

    fun postsFlow(uid: String): Flow<List<Post>> = callbackFlow {
        val reg = db.collection("users").document(uid).collection("posts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .addSnapshotListener { snap, _ ->
                if (snap != null) {
                    trySend(snap.documents.map { d ->
                        @Suppress("UNCHECKED_CAST")
                        Post(
                            id = d.id,
                            caption = d.getString("caption") ?: "",
                            createdAt = d.getTimestamp("createdAt")?.toDate(),
                            status = d.getString("status") ?: "uploaded",
                            platforms = (d.get("platforms") as? List<String>) ?: emptyList(),
                        )
                    })
                }
            }
        awaitClose { reg.remove() }
    }

    fun targetsFlow(uid: String, postId: String): Flow<List<Target>> = callbackFlow {
        val reg = db.collection("users").document(uid).collection("posts").document(postId)
            .collection("targets").addSnapshotListener { snap, _ ->
                if (snap != null) {
                    trySend(snap.documents.map { d ->
                        Target(
                            platform = d.id,
                            status = d.getString("status") ?: "queued",
                            url = d.getString("url"),
                            note = d.getString("note"),
                            error = d.getString("error"),
                        )
                    }.sortedBy { t -> PlatformInfo.of(t.platform)?.ordinal ?: 99 })
                }
            }
        awaitClose { reg.remove() }
    }

    /** Asks the server for the platform's sign-in page. */
    suspend fun authLink(platform: String): String {
        val result = functions.getHttpsCallable("createAuthLink").call(mapOf("platform" to platform)).await()
        val data = result.getData() as Map<*, *>
        return data["url"] as String
    }

    suspend fun disconnect(platform: String) {
        functions.getHttpsCallable("disconnectAccount").call(mapOf("platform" to platform)).await()
    }

    suspend fun retry(uid: String, postId: String, platform: String) {
        db.collection("users").document(uid).collection("posts").document(postId)
            .collection("targets").document(platform).update("status", "queued").await()
    }

    suspend fun deletePost(uid: String, postId: String) {
        db.collection("users").document(uid).collection("posts").document(postId).delete().await()
    }

    /** Registers this phone for "published" notifications. */
    suspend fun saveFcmToken(token: String? = null) {
        val u = uid ?: return
        val t = token ?: Firebase.messaging.token.await()
        db.collection("users").document(u).collection("devices").document(t)
            .set(mapOf("updatedAt" to FieldValue.serverTimestamp())).await()
    }
}
