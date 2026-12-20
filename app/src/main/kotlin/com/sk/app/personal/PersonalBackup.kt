package com.sk.app.personal

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.sk.app.data.backup.BackupArchiveIo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import java.io.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
internal data class PersonalSnapshot(val version: Int = 1,val createdAt: Long = System.currentTimeMillis(),val entries: List<PersonalEntry>,val attachments: List<PersonalAttachment>)

/** Separate, explicit archive of personal data. Files are streamed, not loaded into Room. */
class PersonalBackup(context: Context, private val repository: PersonalRepository) {
    private val context=context.applicationContext
    private val tempDir=File(context.cacheDir,"personal-transfer").apply{mkdirs()}
    private val autoDir=File(context.filesDir,"personal-space/restore-points").apply{mkdirs()}
    private val magic="SKPS1".toByteArray(Charsets.US_ASCII)
    private val metadata="personal.json"
    private val random=SecureRandom()
    private val maxMetadata=64L*1024*1024
    private fun newTemp(suffix:String)=File.createTempFile("space-",suffix,tempDir)

    suspend fun export(uri: Uri, password: CharArray) = withContext(Dispatchers.IO) {
        val result = File.createTempFile("personal-transport-", ".skpersonal", context.cacheDir)
        try {
            exportFile(result, password)
            context.contentResolver.openOutputStream(uri, "w")?.use { out ->
                result.inputStream().use { it.copyTo(out) }
            } ?: error("Не удалось записать архив")
        } finally { result.delete(); password.fill('\u0000') }
    }

    /** Used by the full SK backup as a streamed, independent archive member. */
    internal suspend fun exportFile(target: File, password: CharArray = charArrayOf()) = withContext(Dispatchers.IO) {
        repository.mutex.withLock {
            val zip = newTemp(".zip")
            try {
                writeZip(zip)
                if (password.isEmpty()) zip.copyTo(target, overwrite = true) else encrypt(zip, target, password)
                Unit
            } finally { zip.delete(); password.fill('\u0000') }
        }
    }

    private fun unpack(source: File, zip: File, password: CharArray) {
        val encrypted = source.inputStream().use { it.readNBytesCompat(magic.size).contentEquals(magic) }
        if (encrypted) {
            require(password.isNotEmpty()) { "Введите пароль личного архива" }
            decrypt(source, zip, password)
        } else source.copyTo(zip, overwrite = true)
    }

    internal suspend fun validateFile(source: File, password: CharArray = charArrayOf()) = withContext(Dispatchers.IO) {
        repository.mutex.withLock {
            val zip = newTemp(".zip")
            val stage = File(tempDir, "stage-${UUID.randomUUID()}").apply { mkdirs() }
            try { unpack(source, zip, password); readAndStage(zip, stage); Unit }
            finally { zip.delete(); stage.deleteRecursively(); password.fill('\u0000') }
        }
    }

    suspend fun restore(uri: Uri, password: CharArray): String = withContext(Dispatchers.IO) {
        val incoming = File.createTempFile("personal-transport-", ".source", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                incoming.outputStream().use { input.copyTo(it) }
            } ?: error("Не удалось открыть архив")
            withRestoredFile(incoming, password) { snapshot ->
                "Восстановлено ${snapshot.entries.size} записей, ${snapshot.attachments.size} файлов. Создана локальная страховочная копия."
            }
        } finally { incoming.delete(); password.fill('\u0000') }
    }

    private suspend fun snapshot(): PersonalSnapshot = repository.database.withTransaction {
        PersonalSnapshot(entries = repository.dao.entries(), attachments = repository.dao.attachments())
    }

    private suspend fun replaceRows(snapshot: PersonalSnapshot) = repository.database.withTransaction {
        repository.dao.clear()
        val byId = snapshot.entries.associateBy { it.id }
        fun depth(node: PersonalEntry): Int {
            var parent = node.parentId; var depth = 0
            while (parent != null) { depth++; parent = byId[parent]?.parentId }
            return depth
        }
        snapshot.entries.sortedBy(::depth).forEach { repository.dao.upsert(it) }
        snapshot.attachments.forEach { repository.dao.upsertAttachment(it) }
    }

    internal suspend fun recoverRows(previous: PersonalSnapshot, added: List<String>, committed: Boolean) {
        repository.mutex.withLock {
            if (!committed) replaceRows(previous)
            val obsolete = if (committed) previous.attachments.map { it.id } else added
            obsolete.forEach { repository.file(it).delete() }
        }
    }

    /**
     * Validate all bytes before replacing personal rows; keep previous attachment files until the
     * independent main SK database transaction has succeeded. On a regular exception compensate
     * with the previous snapshot. Combined imports persist the undo journal before the first commit.
     */
    internal suspend fun <T> withRestoredFile(
        source: File,
        password: CharArray = charArrayOf(),
        prepare: (PersonalSnapshot, List<String>) -> Unit = { _, _ -> },
        action: suspend (PersonalSnapshot) -> T
    ): T = withContext(Dispatchers.IO) {
        repository.mutex.withLock {
            val zip = newTemp(".zip")
            val stage = File(tempDir, "stage-${UUID.randomUUID()}").apply { mkdirs() }
            val newFiles = mutableListOf<File>()
            var recovery: File? = null
            var recoveryComplete = false
            var retainNewFiles = false
            try {
                unpack(source, zip, password)
                val incoming = readAndStage(zip, stage)
                val previous = snapshot()
                val safetyZip = newTemp(".zip")
                val safety = File(autoDir, "before-${System.currentTimeMillis()}.skpersonal")
                recovery = safety
                try {
                    writeZip(safetyZip)
                    if (password.isEmpty()) safetyZip.copyTo(safety, overwrite = true) else encrypt(safetyZip, safety, password)
                    recoveryComplete = true
                } finally { safetyZip.delete() }
                val mapping = incoming.attachments.associate { it.id to UUID.randomUUID().toString() }
                for (attachment in incoming.attachments) {
                    val target = repository.file(mapping.getValue(attachment.id))
                    newFiles += target
                    File(stage, attachment.id).copyTo(target)
                }
                val replacement = incoming.copy(
                    entries = incoming.entries.map { it.withDetails(it.details.copy(coverId = it.details.coverId?.let(mapping::get))) },
                    attachments = incoming.attachments.map { it.copy(id = mapping.getValue(it.id)) }
                )
                // Cancellation while committing must not leave the two stores half restored.
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    prepare(previous, mapping.values.toList())
                    replaceRows(replacement)
                    retainNewFiles = true
                    val result = try {
                        action(incoming)
                    } catch (failure: Exception) {
                        try {
                            replaceRows(previous)
                            retainNewFiles = false
                        } catch (rollbackFailure: Exception) {
                            failure.addSuppressed(rollbackFailure)
                            throw IOException("Не удалось откатить личные данные. Страховочная копия сохранена: ${safety.name}", failure)
                        }
                        throw failure
                    }
                    // Cleanup after both stores committed. A failed deletion is an orphan,
                    // not a reason to roll back rows that could point to deleted files.
                    previous.attachments.forEach { runCatching { repository.file(it.id).delete() } }
                    result
                }
            } finally {
                if (!retainNewFiles) newFiles.forEach { it.delete() }
                if (!recoveryComplete) recovery?.delete()
                zip.delete(); stage.deleteRecursively(); password.fill('\u0000')
            }
        }
    }

    private suspend fun writeZip(target:File){
        val snapshot=repository.database.withTransaction{PersonalSnapshot(entries=repository.dao.entries(),attachments=repository.dao.attachments())}
        PersonalRules.validateTree(snapshot.entries)
        ZipOutputStream(target.outputStream().buffered()).use{zip->
            zip.putNextEntry(ZipEntry(metadata));zip.write(personalJson.encodeToString(snapshot).toByteArray());zip.closeEntry()
            snapshot.attachments.forEach{a->val source=repository.file(a.id);require(source.isFile && source.length()==a.size){"Вложение отсутствует или повреждено: ${a.name}"};zip.putNextEntry(ZipEntry("files/${a.id}"));source.inputStream().use{input->val digest=MessageDigest.getInstance("SHA-256");val buffer=ByteArray(65536);while(true){val n=input.read(buffer);if(n<0)break;if(n>0){digest.update(buffer,0,n);zip.write(buffer,0,n)}};require(digest.digest().hex()==a.sha256){"Нарушена целостность вложения: ${a.name}"}};zip.closeEntry()}
        }
    }
    private fun readAndStage(file:File,stage:File):PersonalSnapshot=ZipFile(file).use{zip->
        val names=zip.entries().asSequence().filterNot{it.isDirectory}.map{it.name}.toList();require(names.size==names.distinct().size){"Повторяющиеся файлы архива"}
        val info=zip.getEntry(metadata)?:error("Это не резервная копия личного пространства");require(info.size in 1..maxMetadata){"Некорректный размер метаданных"}
        val bytes = ByteArrayOutputStream()
        BackupArchiveIo.copyChecked(zip, info, bytes, maxMetadata)
        val snapshot = personalJson.decodeFromString<PersonalSnapshot>(bytes.toString(Charsets.UTF_8.name()))
        require(snapshot.version==1){"Версия архива не поддерживается"};PersonalRules.validateTree(snapshot.entries)
        val entries=snapshot.entries.associateBy{it.id};val ids=snapshot.attachments.map{it.id};require(ids.size==ids.distinct().size)
        require(names.toSet()==(listOf(metadata)+ids.map{"files/$it"}).toSet()){ "Состав архива не совпадает с описанием" }
        val available=stage.usableSpace;var total=0L
        snapshot.attachments.forEach{a->require(PersonalRules.validId(a.id)&&entries.containsKey(a.entryId)&&a.size>=0&&a.sha256.matches(Regex("[0-9a-f]{64}")));require(a.size<=available-total){"Недостаточно места для восстановления"};total+=a.size
            val entry=zip.getEntry("files/${a.id}")?:error("Отсутствует вложение");require(entry.size==a.size)
            val digest=MessageDigest.getInstance("SHA-256");var size=0L
            zip.getInputStream(entry).use{input->File(stage,a.id).outputStream().use{out->val buffer=ByteArray(65536);while(true){val n=input.read(buffer);if(n<0)break;if(n==0)continue;size+=n;require(size<=a.size);out.write(buffer,0,n);digest.update(buffer,0,n)}}};require(size==a.size&&digest.digest().hex()==a.sha256){"Не совпадает контрольная сумма вложения"}
        }
        snapshot.entries.forEach{e->e.details.coverId?.let{id->require(snapshot.attachments.any{it.id==id&&it.entryId==e.id})}}
        snapshot
    }
    private fun cipher(mode:Int,password:CharArray,salt:ByteArray,iv:ByteArray):Cipher{
        val spec=PBEKeySpec(password,salt,210_000,256);val bytes=try{SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded}finally{spec.clearPassword()}
        return try{Cipher.getInstance("AES/GCM/NoPadding").apply{init(mode,SecretKeySpec(bytes,"AES"),GCMParameterSpec(128,iv));updateAAD(magic+salt+iv)}}finally{bytes.fill(0)}
    }
    private fun encrypt(input:File,output:File,password:CharArray){val salt=ByteArray(16).also{random.nextBytes(it)};val iv=ByteArray(12).also{random.nextBytes(it)};output.outputStream().buffered().use{out->out.write(magic+salt+iv);CipherOutputStream(out,cipher(Cipher.ENCRYPT_MODE,password,salt,iv)).use{encrypted->input.inputStream().use{it.copyTo(encrypted)}}}}
    private fun decrypt(input:File,output:File,password:CharArray){input.inputStream().buffered().use{source->require(source.readNBytesCompat(magic.size).contentEquals(magic));val salt=source.readNBytesCompat(16);val iv=source.readNBytesCompat(12);require(salt.size==16&&iv.size==12);try{CipherInputStream(source,cipher(Cipher.DECRYPT_MODE,password,salt,iv)).use{decrypted->output.outputStream().use{decrypted.copyTo(it)}}}catch(e:IOException){throw IOException("Неверный пароль или повреждённый архив",e)}}}
    private fun InputStream.readNBytesCompat(count:Int):ByteArray{val array=ByteArray(count);var offset=0;while(offset<count){val n=read(array,offset,count-offset);if(n<0)break;if(n>0)offset+=n};return array.copyOf(offset)}
    suspend fun recoveryPoints(): List<String> = withContext(Dispatchers.IO) {
        autoDir.listFiles()?.filter { it.isFile && it.name.matches(Regex("before-[0-9]+[.]skpersonal")) }
            ?.sortedByDescending { it.lastModified() }?.map { it.name }.orEmpty()
    }
    suspend fun exportRecoveryPoint(name: String, uri: Uri) = withContext(Dispatchers.IO) { repository.mutex.withLock {
        require(name.matches(Regex("before-[0-9]+[.]skpersonal")))
        val source = File(autoDir, name); require(source.isFile) { "Копия не найдена" }
        context.contentResolver.openOutputStream(uri, "w")?.use { out -> source.inputStream().use { it.copyTo(out) } }
            ?: error("Не удалось сохранить страховочную копию")
    } }
    suspend fun clearCache()=withContext(Dispatchers.IO){repository.mutex.withLock{tempDir.listFiles()?.forEach{it.deleteRecursively()}
        // Only stale capture files, not a live system camera request.
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        File(context.cacheDir, "personal-camera").listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
        context.cacheDir.listFiles()?.filter { it.name.startsWith("personal-transport-") && it.lastModified() < cutoff }?.forEach { it.delete() }
        Unit}}
}
