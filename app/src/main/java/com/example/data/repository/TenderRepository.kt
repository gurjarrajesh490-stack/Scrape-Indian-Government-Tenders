package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.SavedTender
import com.example.data.model.Tender
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class TenderRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before modifying cloud bookmarks." }
        return uid
    }

    /** Public read-only live stream of government tenders. */
    fun observeTenders(): Flow<List<Tender>> {
        val path = COLLECTION_TENDERS
        return db.collection(path)
            .limit(250)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    mapTenderSafely(doc)
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    /** Owner-isolated realtime stream of bookmarks under users/{userId}/savedTenders. */
    fun observeSavedTenders(userId: String): Flow<List<SavedTender>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "$COLLECTION_USERS/$userId/$SUBCOLLECTION_SAVED"
        emitAll(
            db.collection(COLLECTION_USERS)
                .document(userId)
                .collection(SUBCOLLECTION_SAVED)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedTender::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveTenderBookmark(tender: Tender): Result<Unit> {
        val safeTenderId = sanitizeDocId(tender.effectiveId)
        var docPath = "$COLLECTION_USERS/unauthenticated/$SUBCOLLECTION_SAVED/$safeTenderId"
        return try {
            val uid = requireUserId()
            require(safeTenderId.isNotBlank()) { "Tender ID must not be blank" }
            val docRef = db.collection(COLLECTION_USERS)
                .document(uid)
                .collection(SUBCOLLECTION_SAVED)
                .document(safeTenderId)
            docPath = docRef.path

            val safeClosingDate = tender.closingDate.trim().take(20).ifBlank { "2026-12-31" }
            val payload = mapOf(
                "userId" to uid,
                "tenderId" to safeTenderId,
                "title" to tender.title.trim().take(400).ifBlank { safeTenderId },
                "department" to tender.department.trim().take(200),
                "sourcePortal" to tender.sourcePortal.trim().take(100),
                "city" to tender.city.lowercase().trim().take(100),
                "state" to tender.state.lowercase().trim().take(100),
                "category" to tender.category.trim().take(100),
                "estimatedValue" to tender.estimatedValue.coerceAtLeast(0.0),
                "emdAmount" to tender.emdAmount.coerceAtLeast(0.0),
                "closingDate" to safeClosingDate,
                "pdfUrl" to tender.pdfUrl.trim().take(1000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeTenderBookmark(tenderId: String): Result<Unit> {
        val safeTenderId = sanitizeDocId(tenderId)
        var docPath = "$COLLECTION_USERS/unauthenticated/$SUBCOLLECTION_SAVED/$safeTenderId"
        return try {
            val uid = requireUserId()
            require(safeTenderId.isNotBlank()) { "Tender ID must not be blank" }
            val docRef = db.collection(COLLECTION_USERS)
                .document(uid)
                .collection(SUBCOLLECTION_SAVED)
                .document(safeTenderId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /** Safe numeric coercion handles Long/Double/Int coming from Python scraper writes. */
    private fun mapTenderSafely(doc: DocumentSnapshot): Tender? {
        val data = doc.data ?: return null
        val estimatedValue = (data["estimated_value"] as? Number)?.toDouble() ?: 0.0
        val emdAmount = (data["emd_amount"] as? Number)?.toDouble() ?: 0.0
        val updatedAt = doc.getTimestamp(
            "updated_at",
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )
        return Tender(
            docId = doc.id,
            tenderId = (data["tender_id"] as? String)?.ifBlank { doc.id } ?: doc.id,
            title = (data["title"] as? String).orEmpty(),
            department = (data["department"] as? String).orEmpty(),
            sourcePortal = (data["source_portal"] as? String).orEmpty(),
            city = (data["city"] as? String).orEmpty().lowercase().trim(),
            state = (data["state"] as? String).orEmpty().lowercase().trim(),
            category = (data["category"] as? String).orEmpty(),
            estimatedValue = estimatedValue,
            emdAmount = emdAmount,
            closingDate = (data["closing_date"] as? String).orEmpty(),
            pdfUrl = (data["pdf_url"] as? String).orEmpty(),
            updatedAt = updatedAt
        )
    }

    private fun sanitizeDocId(raw: String): String =
        raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)

    companion object {
        const val COLLECTION_TENDERS = "tenders"
        const val COLLECTION_USERS = "users"
        const val SUBCOLLECTION_SAVED = "savedTenders"
    }
}
