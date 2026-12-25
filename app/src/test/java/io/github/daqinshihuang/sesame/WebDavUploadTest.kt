package io.github.daqinshihuang.sesame

import com.sun.net.httpserver.HttpServer
import io.github.daqinshihuang.sesame.util.WebDavClient
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

class WebDavUploadTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun davUpload() {
        val requests = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val zip = temp.newFile("test.zip").apply { writeBytes(ByteArray(65537) { it.toByte() }) }
        server.createContext("/") { e ->
            val path = e.requestURI.path
            requests.add(e.requestMethod + " " + path)
            val bytes = e.requestBody.use { it.readBytes() }
            val status = when {
                path.endsWith("login.zip") -> { e.responseHeaders.add("Location", "/login"); 302 }
                path == "/login" -> 200
                path.endsWith("missing.zip") -> 404
                e.requestMethod == "MKCOL" && path.endsWith("/") -> 201
                e.requestMethod == "PROPFIND" && path.endsWith("/") -> 207
                e.requestMethod == "PUT" && bytes.contentEquals(zip.readBytes()) -> 201
                else -> 400
            }
            e.sendResponseHeaders(status, -1)
            e.close()
        }
        server.start()
        try {
            val dav = WebDavClient("http://127.0.0.1:${server.address.port}/dav", "test", "test")
            dav.ensureDirectory("备份/a b")
            dav.putFile("备份/a b/test.zip", zip)
            assertEquals(listOf("MKCOL /dav/备份/", "MKCOL /dav/备份/a b/",
                "PROPFIND /dav/备份/a b/", "PUT /dav/备份/a b/test.zip"), requests.toList())
            for (name in listOf("login.zip", "missing.zip")) {
                try { dav.putFile(name, zip); fail("unexpected upload success") } catch (_: IOException) {}
            }
        } finally { server.stop(0) }
    }
}
