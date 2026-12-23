package org.wishy.browser

import android.content.Context
import android.net.ConnectivityManager
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.mutableStateOf
import java.io.*
import java.net.*
import java.security.*
import java.security.spec.ECGenParameterSpec
import java.util.concurrent.*
import javax.net.ssl.*
import org.json.JSONObject

internal class RemoteServer(private val host: MainActivity, val execute: (JSONObject)->JSONObject) {
    private val prefs = host.getSharedPreferences("remote", Context.MODE_PRIVATE)
    var busy=false
    val paired = mutableStateOf(prefs.contains("token"))
    val status = mutableStateOf("Connecting to Wi-Fi…")
    val ticket = mutableStateOf("")
    private var expires = 0L
    private var address = ""
    private var pin = ""
    private var invitation = ""
    @Volatile private var generation = 0
    @Volatile private var socket: SSLServerSocket? = null
    private val worker = Executors.newSingleThreadExecutor()
    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    private fun secret() = encode(ByteArray(32).also { SecureRandom().nextBytes(it) })
    private fun tls(): Pair<SSLContext,String> {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "StreamyRemoteTLS2"
        if (!store.containsAlias(alias)) {
            KeyPairGenerator.getInstance("EC","AndroidKeyStore").apply {
                initialize(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    // Android TLS may pass a precomputed handshake digest for ECDSA.
                    .setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
                    .build())
                generateKeyPair()
            }
        }
        val fingerprint = encode(MessageDigest.getInstance("SHA-256").digest(store.getCertificate(alias).encoded))
        val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        managers.init(store,null)
        return SSLContext.getInstance("TLS").apply { init(managers.keyManagers,null,null) } to fingerprint
    }
    fun invite() {
        if (address.isEmpty()) return
        status.value="Ready · Waiting for phone"
        invitation = secret()
        expires = SystemClock.elapsedRealtime()+120000
        ticket.value = "streamy5|$address|$pin|$invitation"
    }
    fun cancel() { ticket.value=""; invitation="" }
    fun revoke() {
        cancel()
        prefs.edit().remove("token").apply()
        paired.value=false
    }
    fun start() {
        val id = ++generation
        status.value="Connecting to Wi-Fi…"
        worker.execute {
            try {
                val cm = host.getSystemService(ConnectivityManager::class.java)!!
                val ip = cm.getLinkProperties(cm.activeNetwork)?.linkAddresses?.map { it.address }
                    ?.firstOrNull { it is Inet4Address && it.isSiteLocalAddress } ?: error("No LAN")
                val (ctx, fingerprint) = tls()
                val server = ctx.serverSocketFactory.createServerSocket() as SSLServerSocket
                server.use {
                    socket=server
                    if(id!=generation) return@execute
                    server.reuseAddress=true
                    server.bind(InetSocketAddress(ip, 45873),4)
                    host.runOnUiThread {
                        if(id==generation) {
                            address=ip.hostAddress!!
                            pin=fingerprint
                            status.value="Ready on $address"
                        }
                    }
                    while(id==generation) {
                        val client = server.accept() as SSLSocket
                        fun report(detail:String) {
                            host.runOnUiThread {
                                if(id==generation) status.value="Ready · $detail"
                            }
                        }
                        var stage="TLS"
                        report("Connection received")
                        runCatching {
                            client.use {
                                client.soTimeout=6500
                                client.enabledProtocols=arrayOf("TLSv1.2")
                                client.useClientMode=false
                                client.startHandshake()
                                stage="Read request"
                                report("Secure connection established")
                                val input = DataInputStream(client.inputStream)
                                val size=input.readInt()
                                require(size in 1..262144)
                                val bytes=ByteArray(size)
                                input.readFully(bytes)
                                val request=JSONObject(String(bytes,Charsets.UTF_8))
                                stage="Process request"
                                val task = FutureTask<JSONObject> {
                                    if(id!=generation) JSONObject().put("error","TV is paused")
                                    else runCatching { handle(request) }.getOrElse { JSONObject().put("error","Invalid request or website") }
                                }
                                host.runOnUiThread(task)
                                val response=try { task.get(5,TimeUnit.SECONDS) } finally { task.cancel(false) }
                                stage="Send reply"
                                val reply=response.toString().toByteArray()
                                DataOutputStream(client.outputStream).apply { writeInt(reply.size); write(reply); flush() }
                                report(if(response.has("error")) "Request declined" else "Reply sent")
                            }
                        }.onFailure { error ->
                            // Keep QR contents, credentials and URLs out of diagnostics.
                            val kind=error.javaClass.simpleName
                            report("$stage failed ($kind)")
                            android.util.Log.w("StreamyPair", "$stage: " +
                                generateSequence(error) { it.cause }.take(5).joinToString(" / ") { it.javaClass.simpleName })
                        }
                    }
                }
            } catch (_:Exception) {
                host.runOnUiThread { if(id==generation) status.value="Remote unavailable. Check Wi-Fi and reopen Streamy." }
            }
        }
    }
    private fun handle(q:JSONObject):JSONObject {
        val token=q.optString("token")
        if(q.optString("action")=="pair" && invitation.isNotEmpty() && token==invitation && SystemClock.elapsedRealtime()<expires) {
            val key=secret()
            prefs.edit().putString("token",key).apply()
            cancel()
            paired.value=true
            return JSONObject().put("key",key)
        }
        if(token.isEmpty() || token!=prefs.getString("token",null))
            return JSONObject().put("error","Pair again from Streamy home")
        return execute(q)
    }
    fun stop() {
        generation++
        address=""
        cancel()
        runCatching { socket?.close() }
    }
    fun dispose() { stop(); worker.shutdownNow() }
}
