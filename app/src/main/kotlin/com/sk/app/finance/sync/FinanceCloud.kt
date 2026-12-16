package com.sk.app.finance.sync

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.ClearCredentialStateRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.*
import com.sk.app.BuildConfig
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

internal class FinanceCloud(val auth: FirebaseAuth, val store: FirebaseFirestore) {
    val uid get() = requireNotNull(auth.currentUser).uid
    val spaces get() = store.collection("financeSpaces")
    val invitations get() = store.collection("financeInvitations")
    fun records(id: String) = spaces.document(id).collection("records")

    suspend fun login(activity: Activity) {
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.FIREBASE_WEB).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = CredentialManager.create(activity).getCredential(activity,request)
        val token = GoogleIdTokenCredential.createFrom(result.credential.data).idToken
        auth.signInWithCredential(GoogleAuthProvider.getCredential(token,null)).await()
    }
    suspend fun logout(context: Context) {
        auth.signOut()
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }

    suspend fun existing(): List<Fields> = listOf("owner","member").flatMap { role ->
        spaces.whereEqualTo(role,uid).get(Source.SERVER).await().documents.map {
            it.data.orEmpty() + ("id" to it.id)
        }
    }

    suspend fun create(id: String, title: String, name: String) {
        require(title.isNotBlank() && name.isNotBlank())
        val ref = spaces.document(id)
        store.runTransaction { tr ->
            tr.set(ref,mapOf("owner" to uid,"ownerName" to name,"title" to title,
                "member" to null,"memberName" to null,"invite" to null,"ready" to false))
        }.await()
    }

    suspend fun invite(space: String): String {
        val random = SecureRandom()
        val code = "SK-" + List(4) { (1..5).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"[random.nextInt(32)] }.joinToString("") }.joinToString("-")
        val key = stableId(code)
        val ref = spaces.document(space)
        store.runTransaction { tr ->
            val owner = tr.get(ref)
            require(owner.get("member") == null && owner.get("invite") == null)
            tr.set(invitations.document(key),mapOf("space" to space,"owner" to uid,
                "issued" to FieldValue.serverTimestamp(),"state" to "open","applicant" to null,"name" to null))
            tr.update(ref,"invite",key)
        }.await()
        return code
    }

    suspend fun request(code: String, name: String): String {
        require(name.isNotBlank())
        val key = stableId(code.trim().uppercase())
        val ref = invitations.document(key)
        store.runTransaction { tr ->
            val doc = tr.get(ref)
            require(doc.getString("state") == "open" && doc.getString("owner") != uid)
            tr.update(ref,mapOf("applicant" to uid,"name" to name,"state" to "requested"))
        }.await()
        return key
    }

    suspend fun closeInvite(space: String, key: String, approve: Boolean) {
        val ref = invitations.document(key)
        store.runTransaction { tr ->
            val doc = tr.get(ref)
            val updates = mutableMapOf<String,Any?>("invite" to null)
            if (approve) {
                require(doc.getString("state") == "requested")
                updates["member"] = doc.getString("applicant")
                updates["memberName"] = doc.getString("name")
            }
            tr.update(ref,"state", if (approve) "approved" else "cancelled")
            tr.update(spaces.document(space),updates)
        }.await()
    }

    fun delta(space: String, session: Fields): Query {
        val collection = records(space)
        return if (session.num("seconds") == 0L) collection else collection.whereGreaterThanOrEqualTo(
            "server", Timestamp(session.num("seconds"),session.num("nanos").toInt()))
    }

    suspend fun push(space: String, batch: List<Change>): List<Remote> {
        val collection = records(space)
        // Rules can reject the losing concurrent commit before the SDK gets ABORTED.
        // Re-read through a new transaction once. Never submit the stale version again.
        return try {
            commit(collection,batch)
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
            val observed = batch.map { collection.document(it.doc).get(Source.SERVER).await() }
            if (batch.zip(observed).none { (ch,snap) -> decide(ch,snap.data) != "write" }) throw e
            commit(collection,batch)
        }
    }

    private suspend fun commit(collection: CollectionReference, batch: List<Change>): List<Remote> {
        return store.runTransaction { tr ->
            val current = batch.map { tr.get(collection.document(it.doc)) }
            val observed = mutableListOf<Remote>()
            batch.zip(current).forEach { (change,doc) ->
                when (decide(change,doc.data)) {
                    "write" -> tr.set(doc.reference,change.value + ("server" to FieldValue.serverTimestamp()))
                    else -> observed.add(doc.remote())
                }
            }
            observed
        }.await()
    }

    companion object {
        fun connect(context: Context): FinanceCloud? {
            if (BuildConfig.FIREBASE_PROJECT.isBlank()) return null
            val app = FirebaseApp.getApps(context).find { it.name == "sk-finance" }
                ?: FirebaseApp.initializeApp(context,FirebaseOptions.Builder().setApiKey(BuildConfig.FIREBASE_KEY)
                    .setApplicationId(BuildConfig.FIREBASE_APP).setProjectId(BuildConfig.FIREBASE_PROJECT).build(),"sk-finance")
            return FinanceCloud(FirebaseAuth.getInstance(app),FirebaseFirestore.getInstance(app).apply {
                firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build()
            })
        }
    }
}

internal fun DocumentSnapshot.remote() = Remote(id,requireNotNull(data) - "server",
    requireNotNull(getTimestamp("server")).toDate().time)
