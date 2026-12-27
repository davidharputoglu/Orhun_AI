package com.harputoglu.orhun.util

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread

/**
 * Vérifie sur appareil/émulateur le catalogue distant et le téléchargement réel
 * d'un pack absent de l'APK, puis sa reconnaissance comme installé.
 */
@RunWith(AndroidJUnit4::class)
class LanguagePackCatalogDeviceTest {

    private val newPackJson = """
        {"code":"zz","name":"Test Dili","version":1,"strings":{
          "action_back":"Geri",
          "welcome_message":"Merhaba",
          "padding":"${"x".repeat(150_000)}"
        }}
    """.trimIndent()

    private val catalogJson = """
        {"version":2,"languages":[
          {"code":"zz","name":"Test Dili","version":1,"file":"zz.json","sizeBytes":${newPackJson.toByteArray().size}}
        ]}
    """.trimIndent()

    private fun startPackServer(): Triple<ServerSocket, String, Thread> {
        val server = ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
        val baseUrl = "http://127.0.0.1:${server.localPort}/"
        val serving = thread(isDaemon = true) {
            while (!server.isClosed) {
                runCatching {
                    server.accept().use { socket ->
                        val path = socket.getInputStream().bufferedReader().readLine()
                            ?.split(' ')?.getOrNull(1)?.substringBefore('?').orEmpty()
                        val body = when (path) {
                            "/index.json" -> catalogJson
                            "/zz.json" -> newPackJson
                            else -> null
                        }
                        val output = socket.getOutputStream()
                        if (body == null) {
                            output.write("HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n".toByteArray())
                        } else {
                            val bytes = body.toByteArray(Charsets.UTF_8)
                            val header = "HTTP/1.1 200 OK\r\n" +
                                "Content-Type: application/json; charset=utf-8\r\n" +
                                "Content-Length: ${bytes.size}\r\n" +
                                "Connection: close\r\n\r\n"
                            output.write(header.toByteArray())
                            output.write(bytes)
                        }
                        output.flush()
                    }
                }
            }
        }
        return Triple(server, baseUrl, serving)
    }

    /** Efface les seuls caches mémoire : les fichiers catalog.json et zz.json restent sur disque. */
    private fun simulateAppRestart() {
        val cacheField = LanguagePacks::class.java.getDeclaredField("cache").apply {
            isAccessible = true
        }
        (cacheField.get(LanguagePacks) as MutableMap<*, *>).clear()
        val remoteField = LanguagePacks::class.java.getDeclaredField("remoteCatalog").apply {
            isAccessible = true
        }
        remoteField.set(LanguagePacks, null)
    }

    @Test
    fun cachedCatalogAndDownloadedPackSurviveOfflineRestart() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cacheFile = File(context.filesDir, "language-packs/catalog.json")
        val previousCache = if (cacheFile.isFile) cacheFile.readText() else null
        val (server, baseUrl, serving) = startPackServer()
        try {
            LanguagePacks.delete(context, "zz")
            runBlocking {
                assertTrue(
                    "Catalogue distant mis en cache",
                    LanguagePacks.refreshCatalog(context, baseUrl)
                )
                val entry = LanguagePacks.catalog(context).firstOrNull { it.code == "zz" }
                assertTrue("Pack présent dans le catalogue distant", entry != null)
                assertTrue("Pack téléchargé", LanguagePacks.download(context, entry!!, baseUrl))
            }
            assertTrue(File(context.filesDir, "language-packs/zz.json").isFile)
            assertTrue(File(context.filesDir, "language-packs/catalog.json").isFile)

            // Coupe le serveur local, puis efface uniquement les caches mémoire.
            server.close()
            serving.join(1000)
            simulateAppRestart()

            assertFalse(
                "Rafraîchissement hors ligne impossible",
                runBlocking { LanguagePacks.refreshCatalog(context, baseUrl) }
            )
            val entries = LanguagePacks.catalog(context)
            val restored = entries.firstOrNull { it.code == "zz" }
            assertTrue("Catalogue distant en cache toujours reconnu", restored != null)
            assertEquals("Test Dili", restored!!.nativeName)
            assertEquals("zz.json", restored.file)
            assertEquals(1, restored.version)
            assertEquals(newPackJson.toByteArray().size.toLong(), restored.sizeBytes)

            assertTrue("Pack téléchargé reconnu installé hors ligne", LanguagePacks.isInstalled(context, "zz"))
            val loaded = LanguagePacks.pack(context, "zz")
            assertEquals("Geri", loaded?.strings?.get("action_back"))
            assertEquals("Merhaba", loaded?.strings?.get("welcome_message"))
            assertEquals("Test Dili", loaded?.name)
            assertTrue("Code du pack reconnu hors ligne", LanguagePacks.isKnownCode("zz"))
            assertEquals("Test Dili", LanguagePacks.nativeName("zz"))
        } finally {
            runCatching { server.close() }
            serving.join(1000)
            simulateAppRestart()
            LanguagePacks.delete(context, "zz")
            if (previousCache != null) cacheFile.writeText(previousCache) else cacheFile.delete()
            simulateAppRestart()
        }
    }

    @Test
    fun remoteCatalogDownloadAndInstalledRecognition() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cacheFile = File(context.filesDir, "language-packs/catalog.json")
        val previousCache = if (cacheFile.isFile) cacheFile.readText() else null
        val (server, baseUrl, serving) = startPackServer()
        try {
            LanguagePacks.delete(context, "zz")
            assertTrue("Téléchargement du catalogue distant", runBlocking {
                LanguagePacks.refreshCatalog(context, baseUrl)
            })
            val entry = LanguagePacks.catalog(context).firstOrNull { it.code == "zz" }
            assertTrue("Pack ajouté au catalogue absent", entry != null)
            assertEquals("Test Dili", entry!!.nativeName)
            assertEquals("zz.json", entry.file)
            assertFalse("Le pack neuf ne doit pas être installé avant téléchargement", LanguagePacks.isInstalled(context, "zz"))

            val progress = mutableListOf<Pair<Long, Long>>()
            assertTrue("Téléchargement réel du pack", runBlocking {
                LanguagePacks.download(context, entry, baseUrl) { written, total ->
                    synchronized(progress) { progress += written to total }
                }
            })
            val steps = synchronized(progress) { progress.toList() }
            assertTrue("Progression reçue", steps.isNotEmpty())
            assertTrue("Plusieurs étapes de progression", steps.size >= 3)
            assertTrue("Progression croissante", steps.zipWithNext().all { it.second.first >= it.first.first })
            assertTrue("Taille du catalogue utilisée", steps.all { it.second == entry.sizeBytes })
            assertEquals(
                "Dernier octet téléchargé",
                newPackJson.toByteArray().size.toLong(),
                steps.last().first
            )
            assertTrue("Fichier du pack écrit", File(context.filesDir, "language-packs/zz.json").isFile)
            assertTrue("Pack reconnu installé", LanguagePacks.isInstalled(context, "zz"))
            val loaded = LanguagePacks.pack(context, "zz")
            assertEquals("Geri", loaded?.strings?.get("action_back"))
            assertEquals("Merhaba", loaded?.strings?.get("welcome_message"))
            assertEquals("Test Dili", loaded?.name)
            assertTrue(LanguagePacks.catalog(context).any { it.code == "zz" && it.nativeName == "Test Dili" })
        } finally {
            runCatching { server.close() }
            serving.join(1000)
            simulateAppRestart()
            LanguagePacks.delete(context, "zz")
            if (previousCache != null) cacheFile.writeText(previousCache) else cacheFile.delete()
            simulateAppRestart()
        }
    }
}
