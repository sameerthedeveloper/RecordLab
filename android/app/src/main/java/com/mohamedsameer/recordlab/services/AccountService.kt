package com.mohamedsameer.recordlab.services

import android.app.Activity
import android.content.Context
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.mohamedsameer.recordlab.RecordLabApp
import com.mohamedsameer.recordlab.model.J
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.net.URL

/**
 * Settings > Account on the web: display name, password, college, share links, reset and delete
 * (components/AccountSettings.tsx, lib/college.ts, lib/shareLink.ts, lib/accountReset.ts).
 */
object AccountService {
    private val db get() = FirebaseFirestore.getInstance()
    private val current: FirebaseUser get() = FirebaseAuth.getInstance().currentUser ?: throw RepoError("Sign in first.")
    private val prefs get() = RecordLabApp.instance.getSharedPreferences("recordlab", Context.MODE_PRIVATE)

    val usesPassword: Boolean get() = FirebaseAuth.getInstance().currentUser?.providerData?.any { it.providerId == "password" } == true
    val providers: List<String>
        get() = FirebaseAuth.getInstance().currentUser?.providerData.orEmpty().filter { it.providerId != "firebase" }.map {
            when (it.providerId) { "google.com" -> "Google"; "password" -> "Email and password"; else -> it.providerId }
        }

    // Name and password

    suspend fun setDisplayName(raw: String) {
        val name = raw.trim().take(60)
        if (name.isEmpty()) throw RepoError("Enter a name.")
        current.updateProfile(userProfileChangeRequest { displayName = name }).await()
        current.reload().await()
    }

    suspend fun changePassword(old: String, new: String) {
        val user = current
        val email = user.email ?: throw RepoError("This account has no email.")
        if (new.length < 6) throw RepoError("Use at least 6 characters.")
        user.reauthenticate(EmailAuthProvider.getCredential(email, old)).await()
        user.updatePassword(new).await()
    }

    suspend fun emailPasswordLink() {
        val email = current.email ?: throw RepoError("This account has no email.")
        FirebaseAuth.getInstance().sendPasswordResetEmail(email).await()
    }

    // College

    data class College(val name: String, val domain: String, val source: String, val country: String? = null)

    private val personal = setOf(
        "gmail.com", "googlemail.com", "yahoo.com", "yahoo.in", "yahoo.co.in", "outlook.com", "hotmail.com", "live.com", "msn.com",
        "icloud.com", "me.com", "proton.me", "protonmail.com", "rediffmail.com", "aol.com", "zoho.com", "gmx.com", "mail.com",
    )

    fun domain(email: String?): String? {
        if (email == null || !email.contains("@")) return null
        return email.substringAfterLast("@").trim().lowercase().ifEmpty { null }
    }

    fun isPersonal(d: String) = d in personal
    fun isEducational(d: String) = !isPersonal(d) && (Regex("""(^|\.)(edu|ac)(\.|$)""").containsMatchIn(d) || d.endsWith(".education"))

    private fun candidates(d: String): List<String> {
        val labels = d.split(".")
        return (0 until maxOf(0, labels.size - 1)).map { labels.drop(it).joinToString(".") }
    }

    private fun cached(d: String): College? = prefs.getString("recordlab.college.$d", null)?.let { s ->
        runCatching { J.parse(s) }.getOrNull()?.let { College(it["name"]?.string ?: return null, d, it["source"]?.string ?: "", it["country"]?.string) }
    }

    private fun cache(c: College) = prefs.edit().putString(
        "recordlab.college.${c.domain}",
        J.of("name" to J.Str(c.name), "source" to J.Str(c.source), "country" to (c.country?.let { J.Str(it) } ?: J.Null)).stringify(),
    ).apply()

    /** Cache, then colleges other students entered (Firestore), then the open university-domains list. */
    suspend fun findCollege(email: String?): College? {
        val d = domain(email) ?: return null
        if (isPersonal(d)) return null
        cached(d)?.let { return it }
        for (cand in candidates(d)) {
            val name = runCatching { db.collection("colleges").document(cand).get().await().getString("name") }.getOrNull()
            if (!name.isNullOrEmpty()) return College(name, d, "community").also { cache(it) }
        }
        val list = withContext(Dispatchers.IO) {
            runCatching { URL("https://cdn.jsdelivr.net/gh/Hipo/university-domains-list@master/world_universities_and_domains.json").readText() }.getOrNull()
        } ?: return null
        val arr = runCatching { J.parse(list).array }.getOrNull() ?: return null
        for (cand in candidates(d)) {
            val hit = arr.firstOrNull { u -> u["domains"]?.array?.any { it.string?.lowercase() == cand } == true } ?: continue
            return College(hit["name"]?.string ?: cand, d, "list", hit["country"]?.string).also { cache(it) }
        }
        return null
    }

    suspend fun saveCollege(email: String, raw: String): College {
        val uid = current.uid
        val d = domain(email)
        if (d == null || !isEducational(d)) throw RepoError("Only a college email (like name@college.edu or name@college.ac.in) can add a college.")
        val name = raw.trim().replace(Regex("\\s+"), " ")
        if (name.length !in 3..120) throw RepoError("Enter the full college name (3 to 120 characters).")
        try {
            db.collection("colleges").document(d).set(mapOf("name" to name, "domain" to d, "createdBy" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
        } catch (e: Exception) {
            val existing = runCatching { db.collection("colleges").document(d).get().await().getString("name") }.getOrNull()
            if (!existing.isNullOrEmpty()) return College(existing, d, "community")
            throw e
        }
        return College(name, d, "community").also { cache(it) }
    }

    // Share links

    data class ShareLink(val id: String, val title: String, val url: String, val isFolder: Boolean, val createdAt: Long?)

    /** The user's own links, newest first. A folder link's per-record snapshots are managed through the folder link. */
    suspend fun shareLinks(): List<ShareLink> {
        val snap = db.collection("shares").whereEqualTo("userId", current.uid).get().await()
        return snap.documents.filter { it.get("folderShareId") == null }.map { d ->
            val folder = d.getString("kind") == "folder"
            ShareLink(
                d.id, d.getString("title") ?: "Untitled",
                if (folder) "${Site.URL}/folder/${d.id}" else "${Site.URL}/editor?share=${d.id}",
                folder, d.getTimestamp("createdAt")?.toDate()?.time,
            )
        }.sortedByDescending { it.createdAt ?: Long.MAX_VALUE }
    }

    suspend fun revoke(id: String) {
        val items = db.collection("shares").whereEqualTo("userId", current.uid).whereEqualTo("folderShareId", id).get().await()
        items.documents.forEach { it.reference.delete().await() }
        db.collection("shares").document(id).delete().await()
    }

    // Reset and delete

    /** Layer one: prove it's the owner. Password accounts re-enter it; Google accounts pick Google again. */
    suspend fun verifyOwner(activity: Activity, password: String) {
        val user = current
        val email = user.email
        if (usesPassword && email != null) {
            if (password.isEmpty()) throw RepoError("Enter your password.")
            user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
            return
        }
        val token = RecordLabApp.instance.model.googleIdToken(activity)
        user.reauthenticate(GoogleAuthProvider.getCredential(token, null)).await()
    }

    private suspend fun refs(path: String, field: String, uid: String): List<DocumentReference> =
        db.collection(path).whereEqualTo(field, uid).get().await().documents.map { it.reference }

    private suspend fun deleteAll(refs: List<DocumentReference>) {
        refs.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().await()
        }
    }

    /** Records, share links, hand-ins, subjects and saved settings. */
    private suspend fun wipe(uid: String) {
        deleteAll(refs("documents", "userId", uid) + refs("shares", "userId", uid) + refs("submissions", "studentUid", uid) + db.collection("users").document(uid))
        val e = prefs.edit()
        prefs.all.keys.filter { it.startsWith("recordlab") }.forEach { e.remove(it) }
        e.apply()
    }

    suspend fun resetAccount() = wipe(current.uid)

    suspend fun deleteAccount() {
        val user = current
        wipe(user.uid)
        deleteAll(
            refs("classes", "facultyUid", user.uid) + listOf(
                db.collection("facultyRequests").document(user.uid), db.collection("welcomes").document(user.uid),
                db.collection("profiles").document(user.uid),
            ),
        )
        user.delete().await()
    }
}
