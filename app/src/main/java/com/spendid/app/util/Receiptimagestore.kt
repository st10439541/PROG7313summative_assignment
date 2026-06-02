package com.spendid.app.util

import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import java.io.File

/**
 * Single source of truth for receipt-image storage.
 *
 * Why this exists:
 *  - Gallery URIs from ActivityResultContracts.GetContent() are temporary —
 *    the read permission is revoked when the activity finishes, so the
 *    image cannot be displayed on the next launch.
 *  - Camera files saved to cacheDir can be wiped by the OS at any time.
 *
 * Both cases lose images permanently. To fix it we copy the bytes into
 * filesDir/receipts/ at save time and store the absolute file path in
 * the DB. The app always has read access to its own files dir, so the
 * image survives every restart.
 */
object ReceiptImageStore {

    private const val DIR_NAME = "receipts"

    fun receiptsDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }
    /**
         * Copy the content at [sourceUri] into permanent app storage.
         * Returns the absolute file path on success, null on failure.
         */
    fun persist(context: Context, sourceUri: Uri, showErrorToast: Boolean = true): String? {
        return try {
            val out = File(receiptsDir(context), "receipt_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                out.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: run {
                if (showErrorToast) {
                    Toast.makeText(context, "Failed to read image", Toast.LENGTH_SHORT).show()
                }
                return null
            }
            out.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            if (showErrorToast) {
                Toast.makeText(context, "Failed to save image: ${e.message}", Toast.LENGTH_SHORT).show()
            }
            null
        }
    }
    /**
        * Resolve a stored value back into a Uri suitable for setImageURI.
        * Handles two cases:
        *  - new style: absolute file path like /data/user/0/.../receipts/x.jpg
        *  - legacy:   content:// or file:// URIs from older builds
        */
    fun toDisplayUri(stored: String): Uri {
        return if (stored.startsWith("/")) {
            Uri.fromFile(File(stored))
        } else {
            Uri.parse(stored)
        }
    }
    /** True if the stored value points to an image that actually exists on disk. */
    fun exists(stored: String): Boolean {
        return if (stored.startsWith("/")) {
            File(stored).exists()
        } else {
            true
        }
    }

    fun deleteImage(stored: String): Boolean {
        return if (stored.startsWith("/")) {
            try {
                File(stored).delete()
            } catch (e: Exception) {
                false
            }
        } else {
            false
        }
    }

    fun persistAndUpload(
        context: Context,
        sourceUri: Uri,
        onComplete: (localPath: String?) -> Unit
    ) {
        // Save locally first — always
        val localPath = persist(context, sourceUri, showErrorToast = true)
        if (localPath == null) {
            onComplete(null)
            return
        }

        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            // Offline — local path is enough
            onComplete(localPath)
            return
        }

        val fileName = File(localPath).name
        val storageRef = FirebaseStorage.getInstance()
            .reference.child("receipts/$uid/$fileName")

        storageRef.putFile(Uri.fromFile(File(localPath)))
            .addOnSuccessListener {
                Log.d("Storage", "Receipt uploaded: $fileName")
                onComplete(localPath) // still store local path in DB
            }
            .addOnFailureListener {
                Log.w("Storage", "Upload failed (offline ok): ${it.message}")
                onComplete(localPath) // local path still works
            }
    }
}
