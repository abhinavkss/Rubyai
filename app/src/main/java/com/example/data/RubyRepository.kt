package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Single authenticated repository backed by the provisioned named Firestore database.
 * Every operation scopes strictly to `/users/{userId}/...` matching firestore.rules.
 */
class RubyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireOwnerUid(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing cloud data.")
        check(uid == expectedUserId) { "Active account changed; refusing cross-user access." }
        return uid
    }

    // --- Conversations ---

    fun observeConversations(userId: String): Flow<List<Conversation>> = flow {
        val path = "users/$userId/conversations"
        emitAll(
            db.collection("users").document(userId).collection("conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Conversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        val path = "users/$userId/conversations/$conversationId/messages"
        emitAll(
            db.collection("users").document(userId)
                .collection("conversations").document(conversationId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createConversation(userId: String, firstPrompt: String): Result<String> {
        var docPath = "users/$userId/conversations"
        return try {
            val uid = requireOwnerUid(userId)
            val title = firstPrompt.trim().replace('\n', ' ').take(48).ifBlank { "New Conversation" }
            val docRef = db.collection("users").document(uid).collection("conversations").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to title,
                "lastMessagePreview" to firstPrompt.trim().take(180),
                "messageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendMessage(
        userId: String,
        conversationId: String,
        role: MessageRole,
        content: String,
        emotion: RubyEmotion,
        actionSummary: String? = null
    ): Result<String> {
        var msgPath = "users/$userId/conversations/$conversationId/messages"
        return try {
            val uid = requireOwnerUid(userId)
            val safeContent = content.trim().take(15500).ifBlank { "..." }
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document()
            msgPath = msgRef.path

            val rawMap = mutableMapOf<String, Any?>(
                "userId" to uid,
                "conversationId" to conversationId,
                "role" to role.name,
                "content" to safeContent,
                "emotion" to emotion.name,
                "actionSummary" to actionSummary?.trim()?.take(280)?.ifBlank { null },
                "createdAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            val payload = rawMap.filterValues { it != null } as Map<String, Any>

            db.runBatch { batch ->
                batch.set(msgRef, payload)
                batch.update(
                    convRef,
                    mapOf(
                        "lastMessagePreview" to safeContent.replace('\n', ' ').take(180),
                        "messageCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgPath)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(userId: String, conversationId: String): Result<Unit> {
        val convPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireOwnerUid(userId)
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            // Delete messages first in small batches (bounded client cleanup)
            val msgs = convRef.collection("messages").get().await()
            if (!msgs.isEmpty) {
                val batch = db.batch()
                msgs.documents.forEach { batch.delete(it.reference) }
                batch.delete(convRef)
                batch.commit().await()
            } else {
                convRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, convPath)
            Result.failure(e)
        }
    }

    // --- Long-Term Memories ---

    fun observeMemories(userId: String): Flow<List<RubyMemory>> = flow {
        val path = "users/$userId/memories"
        emitAll(
            db.collection("users").document(userId).collection("memories")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RubyMemory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addMemory(
        userId: String,
        fact: String,
        category: MemoryCategory
    ): Result<String> {
        var path = "users/$userId/memories"
        return try {
            val uid = requireOwnerUid(userId)
            val cleanFact = fact.trim().take(480)
            require(cleanFact.isNotEmpty()) { "Memory text cannot be empty." }
            val docRef = db.collection("users").document(uid).collection("memories").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "fact" to cleanFact,
                    "category" to category.name,
                    "approved" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemory(
        userId: String,
        memoryId: String,
        fact: String,
        category: MemoryCategory,
        approved: Boolean
    ): Result<Unit> {
        val path = "users/$userId/memories/$memoryId"
        return try {
            val uid = requireOwnerUid(userId)
            val cleanFact = fact.trim().take(480)
            require(cleanFact.isNotEmpty()) { "Memory text cannot be empty." }
            db.collection("users").document(uid)
                .collection("memories").document(memoryId)
                .update(
                    mapOf(
                        "fact" to cleanFact,
                        "category" to category.name,
                        "approved" to approved,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(userId: String, memoryId: String): Result<Unit> {
        val path = "users/$userId/memories/$memoryId"
        return try {
            val uid = requireOwnerUid(userId)
            db.collection("users").document(uid)
                .collection("memories").document(memoryId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllMemories(userId: String): Result<Unit> {
        val path = "users/$userId/memories"
        return try {
            val uid = requireOwnerUid(userId)
            val snap = db.collection("users").document(uid).collection("memories").get().await()
            if (!snap.isEmpty) {
                val batch = db.batch()
                snap.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Code Workspace Files ---

    fun observeCodeFiles(userId: String): Flow<List<CodeProjectFile>> = flow {
        val path = "users/$userId/codeFiles"
        emitAll(
            db.collection("users").document(userId).collection("codeFiles")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CodeProjectFile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createCodeFile(
        userId: String,
        fileName: String,
        language: CodeLanguage,
        content: String,
        explanation: String?
    ): Result<String> {
        var path = "users/$userId/codeFiles"
        return try {
            val uid = requireOwnerUid(userId)
            val cleanName = fileName.trim().take(95).ifBlank { "snippet.${language.extension}" }
            val docRef = db.collection("users").document(uid).collection("codeFiles").document()
            path = docRef.path
            val rawMap = mutableMapOf<String, Any?>(
                "userId" to uid,
                "fileName" to cleanName,
                "language" to language.name,
                "content" to content.take(49500),
                "explanation" to explanation?.trim()?.take(3800)?.ifBlank { null },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            val payload = rawMap.filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCodeFile(
        userId: String,
        fileId: String,
        fileName: String,
        language: CodeLanguage,
        content: String,
        explanation: String?
    ): Result<Unit> {
        val path = "users/$userId/codeFiles/$fileId"
        return try {
            val uid = requireOwnerUid(userId)
            val cleanName = fileName.trim().take(95).ifBlank { "snippet.${language.extension}" }
            val rawMap = mutableMapOf<String, Any?>(
                "fileName" to cleanName,
                "language" to language.name,
                "content" to content.take(49500),
                "explanation" to explanation?.trim()?.take(3800)?.ifBlank { null },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            val payload = rawMap.filterValues { it != null } as Map<String, Any>
            db.collection("users").document(uid)
                .collection("codeFiles").document(fileId)
                .update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCodeFile(userId: String, fileId: String): Result<Unit> {
        val path = "users/$userId/codeFiles/$fileId"
        return try {
            val uid = requireOwnerUid(userId)
            db.collection("users").document(uid)
                .collection("codeFiles").document(fileId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
