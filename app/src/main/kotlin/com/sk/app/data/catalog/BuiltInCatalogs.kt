package com.sk.app.data.catalog

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/** Запись встроенной библиотеки готовых сборников. */
@Serializable
data class BuiltInCatalogEntry(
    val id: String,
    val name: String,
    val description: String = "",
    val cover: String? = null,
    val recipeCount: Int = 0
)

/**
 * Встроенная библиотека каталогов.
 *
 * Сборники поставляются с приложением и читаются из ресурсов — интернет не нужен.
 * Каталоги не импортируются автоматически: пользователь сам выбирает нужные.
 */
class BuiltInCatalogs(private val context: Context) {

    private val root = "catalogs"

    suspend fun list(): List<BuiltInCatalogEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val json = context.assets.open("$root/index.json").bufferedReader().use { it.readText() }
            CatalogArchiveFormat.json.decodeFromString(
                ListSerializer(BuiltInCatalogEntry.serializer()),
                json
            )
        }.getOrDefault(emptyList())
    }

    /** Читает готовый каталог вместе с фотографиями. */
    suspend fun read(id: String): CatalogArchiveContent = withContext(Dispatchers.IO) {
        val base = "$root/$id"
        val manifestJson = context.assets.open("$base/${CatalogArchiveFormat.MANIFEST_NAME}")
            .bufferedReader().use { it.readText() }
        val catalogJson = context.assets.open("$base/${CatalogArchiveFormat.CATALOG_NAME}")
            .bufferedReader().use { it.readText() }

        val manifest = CatalogArchiveCodec.parseManifest(manifestJson)
        val (catalog, recipes) = CatalogArchiveCodec.parseCatalog(catalogJson)

        val photos = LinkedHashMap<String, ByteArray>()
        context.assets.list("$base/${CatalogArchiveFormat.PHOTOS_DIR.trimEnd('/')}")
            ?.forEach { name ->
                val bytes = context.assets
                    .open("$base/${CatalogArchiveFormat.PHOTOS_DIR.trimEnd('/')}/$name")
                    .use { it.readBytes() }
                photos["${CatalogArchiveFormat.PHOTOS_DIR}$name"] = bytes
            }

        CatalogArchiveContent(manifest, catalog, recipes, photos)
    }
}
